package vn.edu.docintel.android.review

import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** External bounded workers: a stuck provider cannot prevent caller timeout/cancellation. */
internal object ReviewIo {
    private fun factory(name: String) = ThreadFactory { task -> Thread(task, name).apply { isDaemon = true } }
    private val work = ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, ArrayBlockingQueue(2), factory("review-io"))
    private val cleanup = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(8), factory("review-cleanup"))
    suspend fun <T> run(cancel: () -> Unit = {}, dispose: (T) -> Unit = {}, action: () -> T): T = suspendCancellableCoroutine { continuation ->
        val future = AtomicReference<Future<*>?>()
        continuation.invokeOnCancellation {
            future.get()?.cancel(true); work.purge()
            try { cleanup.execute(cancel) } catch (_: RejectedExecutionException) { /* Cleanup work is bounded too. */ }
        }
        if (continuation.isActive) {
            try {
                val task = work.submit {
                    try {
                        val value = action()
                        continuation.resume(value) { _, discarded, _ -> dispose(discarded) }
                    } catch (failure: Exception) { continuation.resumeWithException(failure) }
                }
                future.set(task)
                if (!continuation.isActive) { task.cancel(true); work.purge() }
            } catch (_: RejectedExecutionException) {
                continuation.resumeWithException(IOException("Review IO capacity is busy"))
            }
        }
    }
}
