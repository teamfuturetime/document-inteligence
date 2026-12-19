package vn.edu.docintel.android.history

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HistoryPrivacyTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun synchronousGateHidesHistoryBeforeOwnerBackendOrDocumentEffectsRun() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); model.bind(historyOwner, historyTarget, HistoryFake()); model.open(); advanceUntilIdle()
        assertNotNull(visibleHistoryState(model, historyOwner, historyTarget, true, true).snapshot)
        for ((owner, target) in listOf(historyOwner.copy(revision = 2) to historyTarget,
            historyOwner.copy(backend = "") to historyTarget,
            historyOwner.copy(backend = "http://127.0.0.1:9000") to historyTarget,
            historyOwner to historyTarget.copy(documentId = "d".repeat(32)),
            historyOwner to historyTarget.copy(latestRunId = "d".repeat(32)))) {
            assertNull(visibleHistoryState(model, owner, target, true, true).snapshot)
            assertFalse(visibleHistoryState(model, owner, target, true, true).open)
        }
        model.clear()
    }
    @Test fun unverifiedBackgroundAndMissingTargetNeverExposeRetainedMetadata() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(); model.bind(historyOwner, historyTarget, HistoryFake()); model.open(); advanceUntilIdle()
        assertNull(visibleHistoryState(model, historyOwner, historyTarget, false, true).snapshot)
        assertNull(visibleHistoryState(model, historyOwner, historyTarget, true, false).snapshot)
        assertNull(visibleHistoryState(model, historyOwner, null, true, true).snapshot)
        model.pause(); assertNull(model.state.snapshot); model.clear()
    }
}
