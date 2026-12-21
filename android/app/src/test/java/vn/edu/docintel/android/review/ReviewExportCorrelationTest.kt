package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportCorrelationTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.bound(port: ReviewFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("A", port.value.target, port); advanceUntilIdle() }
    }
    private val forbidden = object : ExportDestination {
        override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("Stale result must not write") }
    }
    @Test fun staleResultCannotConsumeANewerTicketOrRevalidateItsOwner() = runTest {
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = bound(port)
        model.prepareExport(); val old = model.exportRequest!!.id
        model.acceptExportResult(old, null) { fail("Cancel must not revalidate or fetch") }
        model.prepareExport(); val current = model.exportRequest!!.id
        assertNotEquals(old, current)
        val reads = port.reads
        model.acceptExportResult(old, forbidden) { fail("Stale result must not refresh") }
        advanceUntilIdle()
        assertEquals(current, model.exportRequest?.id)
        assertTrue(model.state.accessVerified); assertTrue(model.hasPendingExport)
        assertEquals(reads, port.reads); assertEquals(0, port.exports)
    }
    @Test fun oldOwnerChooserIsRedactedAndCannotPauseOrPopulateTheNewOwner() = runTest {
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = bound(port)
        model.prepareExport(); val old = model.exportRequest!!.id
        assertTrue(model.markExportLaunched(old))
        model.clear(); model.bind("B", port.value.target, port); advanceUntilIdle()
        assertNull(model.exportRequest?.filename)
        assertNull(model.prepareExport())
        val reads = port.reads
        model.acceptExportResult(old, forbidden) { fail("Old owner cannot refresh the current owner") }
        advanceUntilIdle()
        assertTrue(model.isBoundTo("B")); assertTrue(model.state.accessVerified)
        assertEquals(reads, port.reads); assertEquals(0, port.exports)
        assertNotNull(model.prepareExport())
    }
    @Test fun duplicateDeliveryDoesNotRefreshPauseOrWriteAgain() = runTest {
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = bound(port)
        model.prepareExport(); val id = model.exportRequest!!.id
        var writes = 0; var refreshes = 0
        val destination = object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); writes++ }
        }
        model.acceptExportResult(id, destination) { refreshes++ }
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertEquals(1, writes); assertEquals(1, port.exports)
        model.acceptExportResult(id, forbidden) { refreshes++ }; advanceUntilIdle()
        assertEquals(1, refreshes); assertTrue(model.state.accessVerified)
        assertEquals(1, writes); assertEquals(1, port.exports)
        assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
    @Test fun onlyExplicitUiIntentRequestsChooserLaunchAndRepeatedClicksAreCoalesced() = runTest {
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = bound(port)
        assertNull(model.exportLaunchId)
        model.requestExport(); val id = model.exportRequest!!.id
        assertEquals(id, model.exportLaunchId)
        model.requestExport(); assertEquals(id, model.exportRequest?.id)
        assertTrue(model.markExportLaunched(id)); assertFalse(model.markExportLaunched(id))
        model.acceptExportResult(id, null) { fail("Cancel is local") }
        assertNull(model.exportLaunchId); assertFalse(model.hasPendingExport)
        advanceUntilIdle(); assertEquals(0, port.exports)
    }
    @Test fun recompositionWhilePausedCannotConsumeAnAlreadyLaunchedChooser() = runTest {
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = bound(port)
        model.requestExport(); val id = model.exportRequest!!.id
        assertTrue(model.markExportLaunched(id))
        model.pause()
        assertFalse(model.markExportLaunched(id))
        assertEquals(id, model.exportRequest?.id)
        assertTrue(model.hasPendingExport)
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertFalse(model.markExportLaunched(id))
        assertEquals(id, model.exportRequest?.id)
        var writes = 0
        model.acceptExportResult(id, object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); writes++ }
        }) { }
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertEquals(1, writes); assertEquals(1, port.exports)
        assertNull(model.exportRequest); assertFalse(model.hasPendingExport)
    }
}
