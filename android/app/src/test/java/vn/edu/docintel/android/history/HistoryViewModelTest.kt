package vn.edu.docintel.android.history

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryOwner

internal val historyOwner = LibraryOwner(1, "http://127.0.0.1:8000")
internal open class HistoryFake : HistoryGateway {
    val reads = mutableListOf<HistoryTarget>()
    override fun verify() { }
    override suspend fun read(target: HistoryTarget): HistorySnapshot { reads.add(target); return historySnapshot(target) }
}
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun bindingIsClosedUntilExplicitOpenAndCloseDropsOnlyHistoryMetadata() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); val port = HistoryFake()
        model.bind(historyOwner, historyTarget, port); advanceUntilIdle(); assertTrue(port.reads.isEmpty())
        model.open(); model.open(); model.refresh(); advanceUntilIdle()
        assertEquals(1, port.reads.size); assertEquals(HistoryPhase.READY, model.state.phase)
        model.refresh(); advanceUntilIdle(); assertEquals(2, port.reads.size)
        model.close(); assertNull(model.state.snapshot); assertFalse(model.state.open)
        model.refresh(); advanceUntilIdle(); assertEquals(2, port.reads.size)
        model.clear()
    }
    @Test fun failedReadNeedsManualRefreshAndTimeoutNeverPublishesPartialHistory() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var bad = true
        val port = object : HistoryFake() { override suspend fun read(target: HistoryTarget): HistorySnapshot {
            if (bad) throw IOException("Controlled failure"); return super.read(target)
        } }
        val model = HistoryViewModel(50)
        model.bind(historyOwner, historyTarget, port); model.open(); advanceUntilIdle()
        assertEquals(HistoryPhase.ERROR, model.state.phase)
        bad = false; model.open(); model.bind(historyOwner, historyTarget, port); advanceUntilIdle(); assertNull(model.state.snapshot)
        model.refresh(); advanceUntilIdle(); assertEquals(HistoryPhase.READY, model.state.phase)
        model.clear()
        val slow = object : HistoryFake() { override suspend fun read(target: HistoryTarget): HistorySnapshot { delay(100); return super.read(target) } }
        model.bind(historyOwner, historyTarget, slow); model.open(); advanceUntilIdle()
        assertEquals(HistoryIssue.TIMEOUT, model.state.issue); assertNull(model.state.snapshot); model.clear()
    }
    @Test fun pauseHidesHistoryAndSameOwnerResumeRefreshesOnlyIfItWasOpen() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); val port = HistoryFake()
        model.bind(historyOwner, historyTarget, port); model.open(); advanceUntilIdle()
        model.pause(); assertNull(model.state.snapshot); model.refresh(); advanceUntilIdle(); assertEquals(1, port.reads.size)
        model.bind(historyOwner, historyTarget, port); advanceUntilIdle(); assertEquals(2, port.reads.size)
        model.close(); model.pause(); model.bind(historyOwner, historyTarget, port); advanceUntilIdle()
        assertFalse(model.state.open); assertEquals(2, port.reads.size); model.clear()
    }
}
