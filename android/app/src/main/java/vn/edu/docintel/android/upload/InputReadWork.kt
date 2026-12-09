package vn.edu.docintel.android.upload

import android.os.CancellationSignal
import java.io.Closeable
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine

/** Process-wide quarantine: no more than two reads, including canceled work/cleanup. */
private object InputWorkers {
    val slots = Semaphore(2)
    private fun pool(name: String) = ThreadPoolExecutor(
        2, 2, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(2),
        { task -> Thread(task, name).apply { isDaemon = true } },
    )
    val reads = pool("docintel-input-read")
    val signals = pool("docintel-input-cancel")
    val closes = pool("docintel-input-close")
}

internal class InputCapacityException : IOException("Image reader is busy; select the image again")

/** Internal quiescence diagnostic, including cleanup; never exposes URI/session data. */
internal val inputReadsInFlight: Int get() = 2 - InputWorkers.slots.availablePermits()

/** Coroutine cancellation never waits for provider Binder IO, close, or cancellation callbacks. */
internal suspend fun readInput(action: (InputReadWork) -> ByteArray): ByteArray = suspendCancellableCoroutine { continuation ->
    if (!InputWorkers.slots.tryAcquire()) {
        continuation.resumeWithException(InputCapacityException())
    } else {
        val work = InputReadWork(continuation, action)
        continuation.invokeOnCancellation { work.cancel() }
        // An enqueued Runnable still runs its finally after cancellation; Future.cancel
        // would skip that finally and leak a quarantine slot before the worker starts.
        InputWorkers.reads.execute(work)
    }
}

internal class InputReadWork(
    private val continuation: CancellableContinuation<ByteArray>,
    private val action: (InputReadWork) -> ByteArray,
) : Runnable {
    val signal = CancellationSignal()
    private var canceled = false
    private var participants = 1 // worker plus any scheduled signal/close callbacks
    private val handles = mutableListOf<OwnedHandle>()

    internal class OwnedHandle(resource: AutoCloseable) : Closeable {
        private val value = AtomicReference<AutoCloseable?>(resource)
        // Claim once: concurrent cancellation and worker cleanup cannot double-close a reused fd.
        override fun close() { value.getAndSet(null)?.close() }
    }

    fun own(resource: AutoCloseable): OwnedHandle = synchronized(this) {
        OwnedHandle(resource).also { handles.add(it) }
    }

    fun check() = synchronized(this) {
        if (canceled || Thread.currentThread().isInterrupted) throw InterruptedIOException("Image read canceled")
    }

    fun cancel() {
        synchronized(this) {
            // A resumed value may be canceled after its worker retired. Its resume
            // cleanup wipes bytes; do not resurrect the task or release its slot twice.
            if (canceled || participants == 0) return
            canceled = true
            // Do not interrupt a framework MIME-result waiter and free a slot while
            // its remote provider is still running. Retain ownership until it returns.
            participants += 2
        }
        // CancellationSignal.cancel() can itself call an uncooperative remote listener.
        // Keep it separate from descriptor closure; both remain bounded by the same slots.
        InputWorkers.signals.execute {
            try { signal.cancel() } catch (_: Exception) { /* worker still owns cleanup */ }
            finally { finished() }
        }
        InputWorkers.closes.execute {
            try { closeHandles() } finally { finished() }
        }
    }

    private fun closeHandles() {
        val owned = synchronized(this) { handles.toList().asReversed() }
        for (handle in owned) try { handle.close() } catch (_: Exception) { /* continue closing other handles */ }
    }

    private fun finished() = synchronized(this) {
        participants--
        if (participants == 0) InputWorkers.slots.release()
    }

    override fun run() {
        var bytes: ByteArray? = null
        try {
            check()
            bytes = action(this)
            closeHandles() // Closing an unresponsive provider is also inside the owned budget.
            check()
            continuation.resume(bytes) { _, abandoned, _ -> abandoned.fill(0) }
            bytes = null // ownership passes to caller or the prompt-cancellation cleanup above
        } catch (failure: Exception) {
            continuation.resumeWithException(failure)
        } finally {
            bytes?.fill(0)
            closeHandles() // also closes handles returned after cancellation
            Thread.interrupted()
            finished()
        }
    }
}
