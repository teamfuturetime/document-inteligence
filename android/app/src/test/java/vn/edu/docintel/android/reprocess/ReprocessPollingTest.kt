package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReprocessPollingTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun acceptedIsPendingAndOnlyGetPollingCanPublishTheNewTerminalRun() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() { override suspend fun latest(target: ReprocessTarget) =
            reprocessDocument(run = "d".repeat(32), status = if (++gets == 1) "running" else "succeeded") }
        val model = ReprocessViewModel(pollIntervalMillis = 10)
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); model.confirm(); runCurrent()
        assertEquals(ReprocessPhase.POLLING, model.state.phase); assertEquals("d".repeat(32), model.state.result!!.runId)
        assertNull(model.state.ticket); assertEquals(1, port.posts); assertEquals(0, port.gets)
        advanceUntilIdle(); assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase)
        assertEquals(1, port.posts); assertEquals(2, port.gets); assertNull(model.state.result!!.review); model.clear()
    }
    @Test fun failedOrUnavailableAcceptedRunIsNeverReportedAsSucceeded() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for ((status, phase) in listOf("failed" to ReprocessPhase.FAILED, "unavailable" to ReprocessPhase.UNAVAILABLE)) {
            val port = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket) =
                reprocessDocument(run = "d".repeat(32), status = status).also { posts++ } }
            val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
            model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
            assertEquals(phase, model.state.phase); assertEquals(1, port.posts); assertEquals(0, port.gets); model.clear()
        }
    }
    @Test fun uncertainAckAndTimeoutNeverAllowASecondPostWithoutANewUserDecision() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val uncertain = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket): vn.edu.docintel.android.upload.ProductDocument {
            posts++; throw IOException("Controlled lost ACK")
        } }
        val model = ReprocessViewModel(deadlineMillis = 25, pollIntervalMillis = 10)
        model.bind(reprocessOwner, reprocessDocument(), uncertain); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertEquals(ReprocessIssue.UNKNOWN_ACK, model.state.issue); assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase)
        model.confirm(); model.prepare(); advanceTimeBy(1000); runCurrent(); assertEquals(1, uncertain.posts); assertEquals(0, uncertain.gets)
        model.clear()
        val pending = object : ReprocessFake() { override suspend fun latest(target: ReprocessTarget) =
            reprocessDocument(run = "d".repeat(32), status = "queued").also { gets++ } }
        model.bind(reprocessOwner, reprocessDocument(), pending); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertEquals(ReprocessIssue.TIMEOUT, model.state.issue); assertEquals(1, pending.posts); assertEquals(2, pending.gets)
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase); model.clear()
    }
    @Test fun transientPollFailureAfter202KeepsKnownRunInGetRecoveryInsteadOfUnlockingPreparation() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (failure in listOf(IOException("Controlled GET connection failure"), vn.edu.docintel.android.review.ReviewHttpException(503))) {
            val port = object : ReprocessFake() {
                var unavailable = true
                override suspend fun latest(target: ReprocessTarget): vn.edu.docintel.android.upload.ProductDocument {
                    gets++
                    if (unavailable) throw failure
                    return reprocessDocument(run = "d".repeat(32))
                }
            }
            val model = ReprocessViewModel(pollIntervalMillis = 10)
            model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
            assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase)
            assertEquals(ReprocessIssue.CONNECTION, model.state.issue)
            assertEquals("d".repeat(32), model.state.result!!.runId)
            model.prepare(); model.confirm(); advanceUntilIdle(); assertEquals(1, port.posts)
            port.unavailable = false; model.recover(); advanceUntilIdle(); model.adoptLatest(); advanceUntilIdle()
            assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase); assertEquals(1, port.posts); model.clear()
        }
    }
    @Test fun aNewExplicitCycleWithAnOlderResultStillTreatsPreSubmit503AsRejected() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() {
            var rejected = false
            override suspend fun submit(ticket: ReprocessTicket): vn.edu.docintel.android.upload.ProductDocument {
                posts++
                if (rejected) throw vn.edu.docintel.android.review.ReviewHttpException(503)
                latestValue = reprocessDocument(run = "d".repeat(32))
                return latestValue
            }
        }
        val model = ReprocessViewModel()
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase)
        port.rejected = true; model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertEquals(ReprocessPhase.ERROR, model.state.phase); assertEquals(ReprocessIssue.REJECTED, model.state.issue)
        assertEquals(2, port.posts); model.clear()
    }
    @Test fun dirtyReviewBetweenPreparationAndConfirmationPreventsAnySubmission() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReprocessFake(); val model = ReprocessViewModel()
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); advanceUntilIdle()
        model.confirm { false }; advanceUntilIdle(); assertEquals(0, port.posts)
        assertNull(model.state.ticket); assertEquals(ReprocessIssue.NAVIGATION_BLOCKED, model.state.issue); model.clear()
    }
}
