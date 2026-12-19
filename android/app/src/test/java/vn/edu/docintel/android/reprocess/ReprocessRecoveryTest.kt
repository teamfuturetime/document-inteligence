package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.upload.ProductDocument

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReprocessRecoveryTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun conflictReadsLatestAndWaitsForUserAdoptionWithoutResubmitting() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() {
            override suspend fun submit(ticket: ReprocessTicket): ProductDocument { posts++; throw ReviewHttpException(409) }
            override suspend fun latest(target: ReprocessTarget) = reprocessDocument(run = "e".repeat(32)).also { gets++ }
        }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertEquals(ReprocessPhase.COMPARISON, model.state.phase); assertEquals(1, port.gets); assertEquals(1, port.posts)
        assertNull(model.state.result); assertEquals("e".repeat(32), model.state.comparison!!.runId)
        model.confirm(); model.prepare(); advanceUntilIdle(); assertEquals(1, port.posts)
        model.adoptLatest(); advanceUntilIdle(); assertEquals("e".repeat(32), model.state.result!!.runId)
        assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase); assertEquals(1, port.posts); model.clear()
    }
    @Test fun lostAckRecoveryIsOnlyGetThenManualAdoptionBeforeFollowingTheNewRun() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() {
            override suspend fun submit(ticket: ReprocessTicket): ProductDocument { posts++; throw IOException("Controlled truncated ACK") }
            override suspend fun latest(target: ReprocessTarget) = reprocessDocument(run = "d".repeat(32), status = if (++gets == 1) "queued" else "succeeded")
        }
        val model = ReprocessViewModel(pollIntervalMillis = 10); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle(); assertEquals(0, port.gets)
        model.recover(); advanceUntilIdle(); assertEquals(ReprocessPhase.COMPARISON, model.state.phase)
        assertNull(model.state.result); assertEquals(1, port.posts); assertEquals(1, port.gets)
        model.adoptLatest(); advanceUntilIdle(); assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase)
        assertEquals(1, port.posts); assertEquals(2, port.gets); model.clear()
    }
    @Test fun unchangedLatestAfterUnknownAckStillNeedsADecisionAndDirtyReviewBlocksAdoption() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket): ProductDocument {
            posts++; throw IOException("Controlled ACK loss")
        } }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle(); model.recover(); advanceUntilIdle()
        assertEquals(ReprocessPhase.COMPARISON, model.state.phase); assertNull(model.state.result)
        assertEquals(reprocessDocument().runId, model.state.comparison!!.runId)
        model.adoptLatest { false }; advanceUntilIdle(); assertNull(model.state.result)
        assertEquals(ReprocessIssue.NAVIGATION_BLOCKED, model.state.issue); assertEquals(1, port.posts); model.clear()
    }
    @Test fun recoveryReadFailureNeverUnlocksAWriteRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() {
            override suspend fun submit(ticket: ReprocessTicket): ProductDocument { posts++; throw IOException("Controlled lost ACK") }
            override suspend fun latest(target: ReprocessTarget): ProductDocument { gets++; throw ReviewHttpException(503) }
        }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle(); model.recover(); advanceUntilIdle()
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase)
        model.prepare(); model.confirm(); advanceUntilIdle(); assertEquals(1, port.posts); assertEquals(1, port.gets); model.clear()
    }
}
