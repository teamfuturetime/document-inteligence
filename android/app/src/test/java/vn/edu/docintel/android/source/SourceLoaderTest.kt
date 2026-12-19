package vn.edu.docintel.android.source

import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

internal class TestSourceImage(override val frame: SourceFrame) : SourceImage {
    override val width = frame.width
    override val height = frame.height
    var closes = 0
    override fun close() { closes++ }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SourceLoaderTest {
    private val evidence = SourceEvidence.fromProduct(sourceProduct())
    private val direct = Executor { it.run() }
    @Test fun verifiesBeforeFetchAndAfterDecodeAndWipesEncodedBytes() = runTest {
        val bytes = byteArrayOf(1, 2, 3); var checks = 0
        val image = TestSourceImage(evidence.target.frame)
        val loader = SourceLoader({ checks++ }, { target, _ -> assertEquals(evidence.target, target); bytes },
            { input, _, verify -> assertArrayEquals(byteArrayOf(1, 2, 3), input); verify(); image }, direct, direct, SourceWork(1))
        assertSame(image, loader.load(evidence)); assertTrue(checks >= 3)
        assertArrayEquals(ByteArray(3), bytes); assertEquals(0, image.closes)
    }
    @Test fun cancellationBeforeWorkerLaunchNeverFetchesAndRetiresCapacity() = runTest {
        var pending: Runnable? = null; var fetches = 0
        val capacity = SourceWork(1)
        val loader = SourceLoader({}, { _, _ -> fetches++; byteArrayOf(1) }, { _, frame, _ -> TestSourceImage(frame) },
            Executor { pending = it }, direct, capacity)
        val job = launch { loader.load(evidence) }; runCurrent(); job.cancel(); runCurrent()
        pending!!.run(); assertEquals(0, fetches); capacity.acquire().close()
    }
    @Test fun promptCancellationClosesAnImageBeforeDelivery() = runTest {
        var pending: Runnable? = null
        val bytes = byteArrayOf(1); val image = TestSourceImage(evidence.target.frame)
        val loader = SourceLoader({}, { _, _ -> bytes }, { _, _, _ -> image }, Executor { pending = it }, direct, SourceWork(1))
        val job = launch { loader.load(evidence); fail("Canceled image published") }
        runCurrent(); pending!!.run(); job.cancel(); runCurrent()
        assertEquals(1, image.closes); assertArrayEquals(byteArrayOf(0), bytes)
    }
    @Test fun failedDecoderWipesBytesAndExecutorRejectionReleasesCapacity() = runTest {
        val bytes = byteArrayOf(1); val capacity = SourceWork(1)
        val loader = SourceLoader({}, { _, _ -> bytes }, { _, _, _ -> throw IOException("Controlled decode") }, direct, direct, capacity)
        try { loader.load(evidence); fail("Expected decode failure") } catch (_: IOException) { }
        assertArrayEquals(byteArrayOf(0), bytes); capacity.acquire().close()
        val rejected = SourceLoader({}, { _, _ -> fail("No fetch"); bytes }, { _, frame, _ -> TestSourceImage(frame) },
            Executor { throw RejectedExecutionException() }, direct, capacity)
        try { rejected.load(evidence); fail("Expected capacity failure") } catch (_: SourceBusyException) { }
        capacity.acquire().close()
    }
}
