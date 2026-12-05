package vn.edu.docintel.android.upload

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.*
import org.junit.After
import org.junit.Test
import vn.edu.docintel.android.selection.ContentImageReader

class UploadInputCancellationTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val authority = Uri.parse("content://vn.edu.docintel.android.test.uploadgate")
    private fun uri(name: String) = Uri.withAppendedPath(authority, name)
    private fun stat(name: String) = resolver.call(authority, "stats", null, null)!!.getInt(name)
    private suspend fun waitFor(label: String = "provider event", check: () -> Boolean) {
        val reached = withTimeoutOrNull(5000) { while (!check()) delay(10); true }
        assertEquals("$label: started=${stat("started")}, canceled=${stat("canceled")}, closed=${stat("closed")}, inFlight=$inputReadsInFlight", true, reached)
    }
    @After fun drainQuarantinedWork() = runBlocking {
        resolver.call(authority, "release", null, null)
        waitFor("worker/cleanup retirement") { inputReadsInFlight == 0 }
    }

    @Test fun mimeQueryOpenAndPipeStagesAllHonorTimeoutBeforeProviderRelease() = runBlocking {
        val preview = ContentImageReader(resolver).read(uri("png"))
        try {
            for (stage in listOf("held-type", "held-query", "hostile-open", "held-read")) {
                resolver.call(authority, "hold", null, null)
                try {
                    val task = async {
                        withTimeoutOrNull(1500) { UploadInput(resolver).read(preview.image.copy(uri = uri(stage))) }
                    }
                    waitFor("$stage entered") { stat("started") == 1 }
                    assertNull("Deadline must return before releasing $stage", withTimeout(3000) { task.await() })
                    if (stage == "held-query" || stage == "hostile-open") waitFor("$stage canceled") { stat("canceled") == 1 }
                    if (stage == "held-read") waitFor { stat("closed") == 1 }
                } finally {
                    resolver.call(authority, "release", null, null)
                    waitFor("worker/cleanup retirement") { inputReadsInFlight == 0 }
                }
            }
        } finally { preview.bitmap.recycle() }
    }

    @Test fun cancelSignalsQueryAndOpenWithoutWaitingOnMain() = runBlocking {
        val preview = ContentImageReader(resolver).read(uri("png"))
        try {
            for (stage in listOf("held-query", "held-open")) {
                resolver.call(authority, "hold", null, null)
                try {
                    val task = async(Dispatchers.Main) { UploadInput(resolver).read(preview.image.copy(uri = uri(stage))) }
                    waitFor("$stage entered") { stat("started") == 1 }
                    val duration = withContext(Dispatchers.Main) {
                        val start = SystemClock.elapsedRealtime(); task.cancel(); SystemClock.elapsedRealtime() - start
                    }
                    assertTrue("Cancel must not run Binder cleanup on main", duration < 250)
                    withTimeout(2000) { task.cancelAndJoin() }
                    waitFor("$stage canceled") { stat("canceled") == 1 }
                } finally { resolver.call(authority, "release", null, null) }
            }
        } finally { preview.bitmap.recycle() }
    }

    @Test fun canceledPipeReadClosesReaderWhileWriterRemainsHeld() = runBlocking {
        val preview = ContentImageReader(resolver).read(uri("png"))
        resolver.call(authority, "hold", null, null)
        try {
            val task = async(Dispatchers.Main) { UploadInput(resolver).read(preview.image.copy(uri = uri("held-read"))) }
            waitFor("pipe entered") { stat("started") == 1 }
            withTimeout(2000) { task.cancelAndJoin() }
            waitFor { stat("closed") == 1 }
        } finally { resolver.call(authority, "release", null, null); preview.bitmap.recycle() }
    }

    @Test fun descriptorReturnedAfterCancellationIsClosedBeforeRetiringWorker() = runBlocking {
        val preview = ContentImageReader(resolver).read(uri("png"))
        resolver.call(authority, "hold", null, null)
        try {
            val task = async { UploadInput(resolver).read(preview.image.copy(uri = uri("late-pipe"))) }
            waitFor("late descriptor open entered") { stat("started") == 1 }
            withTimeout(2000) { task.cancelAndJoin() }
            assertTrue(inputReadsInFlight > 0)
            // Release only open(), leaving the pipe writer alive as the close oracle.
            resolver.call(authority, "unblock", null, null)
            waitFor("late pipe reader closed") { stat("closed") == 1 }
            waitFor("late descriptor worker retired") { inputReadsInFlight == 0 }
        } finally { resolver.call(authority, "release", null, null); preview.bitmap.recycle() }
    }

    @Test fun blockedCancellationListenerCannotPreventHandleClosureOrHoldMain() = runBlocking {
        val entered = CountDownLatch(1); val signalEntered = CountDownLatch(1)
        val releaseSignal = CountDownLatch(1); val readFinished = CountDownLatch(1)
        val task = async {
            readInput { work ->
                work.signal.setOnCancelListener {
                    signalEntered.countDown()
                    check(releaseSignal.await(10, TimeUnit.SECONDS)) { "Test signal emergency deadline" }
                }
                work.own(Closeable { readFinished.countDown() })
                entered.countDown()
                check(readFinished.await(10, TimeUnit.SECONDS)) { "Test read emergency deadline" }
                work.check(); byteArrayOf(1)
            }
        }
        try {
            withTimeout(5000) { while (entered.count > 0) delay(10) }
            val duration = withContext(Dispatchers.Main) {
                val start = SystemClock.elapsedRealtime(); task.cancel(); SystemClock.elapsedRealtime() - start
            }
            assertTrue(duration < 250)
            withTimeout(2000) { task.cancelAndJoin() }
            assertTrue(signalEntered.await(5, TimeUnit.SECONDS))
            assertTrue("Close must run independently of the blocked signal", readFinished.await(5, TimeUnit.SECONDS))
            assertEquals(1L, releaseSignal.count)
            assertTrue("Signal cleanup still owns its bounded slot", inputReadsInFlight > 0)
        } finally { releaseSignal.countDown(); readFinished.countDown() }
    }

    @Test fun hostileMimeReadsCannotAccumulateWorkersAcrossReadersAndRetries() = runBlocking {
        val preview = ContentImageReader(resolver).read(uri("png"))
        resolver.call(authority, "hold", null, null)
        try {
            // Ignore cancellation in getType; both process-wide slots must stay quarantined.
            repeat(2) { index ->
                val task = async { UploadInput(resolver).read(preview.image.copy(uri = uri("held-type"))) }
                waitFor("hostile MIME worker ${index + 1}") { stat("started") == index + 1 }
                withTimeout(2000) { task.cancelAndJoin() }
            }
            repeat(5) {
                try {
                    withTimeout(2000) { UploadInput(resolver).read(preview.image) }
                    fail("New reader bypassed the process-wide bound")
                } catch (_: InputCapacityException) { }
            }
            assertEquals(2, stat("started"))
        } finally { resolver.call(authority, "release", null, null); preview.bitmap.recycle() }
        // Eventual completion releases the quarantine, rather than permanently exhausting it.
        withTimeout(5000) {
            while (true) {
                try { UploadInput(resolver).read(preview.image).fill(0); break }
                catch (_: InputCapacityException) { delay(10) }
            }
        }
    }

    @Test fun blockedCloseCannotHoldCallerOrLeakLateBytes() = runBlocking {
        val started = CountDownLatch(1); val release = CountDownLatch(1); val closed = CountDownLatch(1)
        val bytes = byteArrayOf(1, 2, 3)
        val task = async {
            readInput { work ->
                work.own(Closeable {
                    started.countDown()
                    try {
                        while (release.count > 0) try { release.await(20, TimeUnit.MILLISECONDS) }
                        catch (_: InterruptedException) { /* simulate non-cooperative close */ }
                    } finally { closed.countDown() }
                })
                bytes
            }
        }
        try {
            withTimeout(5000) { while (started.count > 0) delay(10) }
            withTimeout(2000) { task.cancelAndJoin() }
            assertEquals(1L, release.count)
        } finally { release.countDown() }
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        withTimeout(5000) { while (bytes.any { it != 0.toByte() }) delay(10) }
    }
}
