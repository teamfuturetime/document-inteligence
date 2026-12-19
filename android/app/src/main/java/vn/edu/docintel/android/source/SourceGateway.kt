package vn.edu.docintel.android.source

import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient

interface SourceGateway {
    fun verify()
    suspend fun load(evidence: SourceEvidence): SourceImage
}

private object SourceExecutors {
    private fun pool(name: String) = ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(2),
        { task -> Thread(task, name).apply { isDaemon = true } })
    val reads: Executor = pool("docintel-source-read")
    val cancellations: Executor = pool("docintel-source-cancel")
}

/** IO and disconnect execute away from main; abandoned deliveries release their image ownership. */
class SourceLoader(
    private val verifyOwner: () -> Unit,
    private val fetch: (SourceTarget, CallCancellation) -> ByteArray,
    private val decode: (ByteArray, SourceFrame, () -> Unit) -> SourceImage,
    private val workers: Executor = SourceExecutors.reads,
    private val cancellations: Executor = SourceExecutors.cancellations,
    private val capacity: SourceWork = SourceWork.shared,
) : SourceGateway {
    override fun verify() = verifyOwner()

    override suspend fun load(evidence: SourceEvidence): SourceImage = suspendCancellableCoroutine { continuation ->
        val ownership = try { capacity.acquire() } catch (failure: Exception) {
            continuation.resumeWithException(failure); return@suspendCancellableCoroutine
        }
        val signal = CallCancellation()
        val canceled = AtomicBoolean()
        continuation.invokeOnCancellation {
            canceled.set(true)
            val participant = ownership.retain()
            if (participant != null) try {
                cancellations.execute { try { signal.cancel() } finally { participant.close() } }
            } catch (_: RejectedExecutionException) {
                // The bounded socket timeout and worker finally still own cleanup; never block main.
                participant.close()
            }
        }
        try {
            workers.execute {
                var bytes: ByteArray? = null
                var image: SourceImage? = null
                fun current() {
                    if (canceled.get()) throw InterruptedIOException("Source load canceled")
                    signal.check(); verifyOwner()
                }
                try {
                    current()
                    bytes = fetch(evidence.target, signal)
                    current(); SourceLimits.requireLength(checkNotNull(bytes).size.toLong())
                    image = decode(checkNotNull(bytes), evidence.target.frame, ::current)
                    current()
                    if (image.frame != evidence.target.frame) throw IOException("Decoded source frame changed")
                    continuation.resume(checkNotNull(image)) { _, abandoned, _ -> abandoned.close() }
                    image = null
                } catch (failure: Exception) { continuation.resumeWithException(failure) }
                finally { image?.close(); bytes?.fill(0); ownership.close() }
            }
        } catch (_: RejectedExecutionException) {
            ownership.close(); continuation.resumeWithException(SourceBusyException())
        }
    }
}

fun androidSourceGateway(endpoint: BackendEndpoint, client: SessionClient): SourceGateway {
    val http = SourceHttp(endpoint, client, client.lease())
    return SourceLoader(http::verify, http::image, SourceDecoder::decode)
}
