package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportCompletionTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.bound(port: ReviewFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("A", port.value.target, port); advanceUntilIdle(); it.prepareExport() }
    }
    @Test fun successRequiresFreshSnapshotAfterDestinationCompletesAndBytesAreWiped() = runTest {
        val original = "{\n  \"server\":\"nguyên bytes 🛒\"\n}\n".toByteArray()
        val buffer = original.clone()
        val port = object : ReviewFake(invoiceExportFixture()) {
            override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; return buffer }
        }
        val model = bound(port)
        var copied: ByteArray? = null
        model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); copied = bytes.clone() }
        })
        advanceUntilIdle()
        assertArrayEquals(original, copied)
        assertTrue(buffer.all { it == 0.toByte() })
        assertEquals(2, port.reads)
        assertEquals(ReviewNotice.EXPORTED, model.state.notice)
        assertEquals(original.size, model.state.exported!!.sizeBytes)
        assertEquals(1, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
    @Test fun remoteRevisionChangeDuringWriteCannotProduceSuccessOrReplay() = runTest {
        val port = ReviewFake(invoiceExportFixture()); val model = bound(port)
        val original = port.value
        var writes = 0
        model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); writes++; port.value = port.value.copy(revision = 2) }
        })
        advanceUntilIdle()
        assertEquals(1, writes); assertNull(model.state.exported); assertNotEquals(ReviewNotice.EXPORTED, model.state.notice)
        assertTrue(model.state.needsComparison)
        assertEquals(original, model.state.snapshot)
        assertEquals(2L, model.state.comparison?.latest?.revision)
        model.useServerAfterComparison(); advanceUntilIdle()
        assertEquals(2L, model.state.snapshot?.revision)
        assertEquals(1, port.exports); assertEquals(1, writes)
        assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
    @Test fun export409PerformsReadOnlyComparisonWithoutOpeningDestination() = runTest {
        val port = object : ReviewFake(invoiceExportFixture()) {
            override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; value = value.copy(revision = 2); throw ReviewHttpException(409) }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("409 must not open destination") }
        })
        advanceUntilIdle()
        assertTrue(model.state.needsComparison); assertEquals(2L, model.state.comparison?.latest?.revision)
        assertEquals(2, port.reads); assertEquals(1, port.exports)
        model.useServerAfterComparison(); advanceUntilIdle(); assertEquals(1, port.exports)
        assertNull(model.state.exported); assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
    @Test fun destinationFailureNeverCreatesSuccessAndStillDisposesServerBuffer() = runTest {
        val buffer = "server bytes".toByteArray()
        val port = object : ReviewFake(invoiceExportFixture()) {
            override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; return buffer }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { throw IOException("controlled I/O failure") }
        })
        advanceUntilIdle()
        assertNull(model.state.exported); assertNull(model.state.notice); assertEquals(ReviewIssue.CONNECTION, model.state.issue)
        assertTrue(buffer.all { it == 0.toByte() }); assertFalse(model.hasPendingExport)
        assertEquals(1, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
}
