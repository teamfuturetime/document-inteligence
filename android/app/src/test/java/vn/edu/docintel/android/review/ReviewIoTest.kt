package vn.edu.docintel.android.review

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ReviewIoTest {
    @Test fun timeoutCompletesWhileUncooperativeWorkerIsStillHeld() = runBlocking<Unit> {
        val started = CountDownLatch(1); val release = CountDownLatch(1); val cleanup = CountDownLatch(1); val disposed = CountDownLatch(1)
        val bytes = byteArrayOf(9)
        val job = async(Dispatchers.Default) {
            runCatching { withTimeout(1000) { ReviewIo.run(cancel = { cleanup.countDown() }, dispose = { value: ByteArray -> value.fill(0); disposed.countDown() }) {
                started.countDown()
                while (release.count > 0) try { release.await() } catch (_: InterruptedException) { /* Controlled uncooperative provider. */ }
                bytes
            } } }
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val failure = withTimeout(5000) { job.await() }.exceptionOrNull()
            assertTrue(failure is TimeoutCancellationException)
            assertEquals(1L, release.count)
            assertTrue(cleanup.await(2, TimeUnit.SECONDS))
        } finally { release.countDown() }
        assertTrue(disposed.await(5, TimeUnit.SECONDS)); assertArrayEquals(byteArrayOf(0), bytes)
    }
}
