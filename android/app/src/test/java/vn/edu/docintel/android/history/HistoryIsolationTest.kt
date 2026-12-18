package vn.edu.docintel.android.history

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryIsolationTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun oldDocumentResponseCannotOverwriteNewDocumentEvenIfCancellationIsIgnored() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val old = object : HistoryFake() { override suspend fun read(target: HistoryTarget) = withContext(NonCancellable) { release.await(); super.read(target) } }
        val model = HistoryViewModel(); val fresh = historyTarget.copy(documentId = "d".repeat(32)); val next = HistoryFake()
        model.bind(historyOwner, historyTarget, old); model.open(); runCurrent()
        model.bind(historyOwner, fresh, next); runCurrent()
        assertEquals(fresh, model.state.snapshot!!.target)
        release.complete(Unit); advanceUntilIdle()
        assertEquals(fresh, model.state.snapshot!!.target); assertEquals(1, next.reads.size); model.clear()
    }
    @Test fun ownerAndBackendChangesClearPanelUntilANewExplicitOpen() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); val port = HistoryFake()
        model.bind(historyOwner, historyTarget, port); model.open(); advanceUntilIdle()
        for (owner in listOf(historyOwner.copy(revision = 2), historyOwner.copy(backend = "http://127.0.0.1:9000"))) {
            val next = HistoryFake(); model.bind(owner, historyTarget, next); advanceUntilIdle()
            assertFalse(model.state.open); assertNull(model.state.snapshot); assertTrue(next.reads.isEmpty())
            model.open(); advanceUntilIdle(); assertNotNull(model.state.snapshot)
        }
        model.clear(); assertNull(model.state.target); assertNull(model.state.snapshot)
    }
    @Test fun unconfiguredOwnerClearsOpenHistoryWithoutBindingOrReading() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); val old = HistoryFake()
        model.bind(historyOwner, historyTarget, old); model.open(); advanceUntilIdle()
        assertNotNull(model.state.snapshot)
        val unconfigured = historyOwner.copy(backend = "")
        val rejected = HistoryFake(); model.bind(unconfigured, historyTarget, rejected); model.open(); advanceUntilIdle()
        assertTrue(rejected.reads.isEmpty()); assertFalse(model.state.open); assertNull(model.state.snapshot)
        assertFalse(model.isBoundTo(unconfigured, historyTarget)); model.clear()
    }
    @Test fun aLateFailureAfterCloseCannotReopenHistoryOrEraseANewRead() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val old = object : HistoryFake() { override suspend fun read(target: HistoryTarget): HistorySnapshot = withContext(NonCancellable) { release.await(); throw IOException("Controlled late failure") } }
        val model = HistoryViewModel()
        model.bind(historyOwner, historyTarget, old); model.open(); runCurrent(); model.close()
        val next = HistoryFake(); val changed = historyTarget.copy(latestRunId = "e".repeat(32))
        model.bind(historyOwner, changed, next); model.open(); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertEquals(changed, model.state.snapshot!!.target); assertNull(model.state.issue); model.clear()
    }
}
