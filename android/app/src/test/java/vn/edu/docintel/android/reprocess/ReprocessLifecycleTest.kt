package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductDocument

@OptIn(ExperimentalCoroutinesApi::class)
class ReprocessLifecycleTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun pauseDuringSubmittedRequestNeedsGetRecoveryAndResumeNeverResubmits() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val port = object : ReprocessFake() {
            override suspend fun submit(ticket: ReprocessTicket) = withContext(NonCancellable) { posts++; release.await(); reprocessDocument(run = "d".repeat(32), status = "queued") }
            override suspend fun latest(target: ReprocessTarget) = reprocessDocument(run = "d".repeat(32)).also { gets++ }
        }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); runCurrent(); model.pause()
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase)
        model.bind(reprocessOwner, reprocessDocument(), port); model.confirm(); model.prepare()
        release.complete(Unit); advanceUntilIdle(); assertEquals(1, port.posts); assertNull(model.state.result)
        model.recover(); advanceUntilIdle(); model.adoptLatest(); advanceUntilIdle()
        assertEquals(1, port.posts); assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase); model.clear()
    }
    @Test fun pausingConfirmationDismissesItAndClosedResumeHasNoAutomaticWriteOrPreparation() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = ReprocessViewModel(); val port = ReprocessFake()
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); advanceUntilIdle()
        model.pause(); model.confirm(); assertNull(model.state.ticket)
        model.bind(reprocessOwner, reprocessDocument(), port); advanceUntilIdle()
        assertEquals(ReprocessPhase.IDLE, model.state.phase); assertEquals(1, port.prepares); assertEquals(0, port.posts); model.clear()
    }
    @Test fun ownerBackendAndNewDocumentDropResultsAndLateSubmittedResponsesCannotCrossContexts() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val old = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket) = withContext(NonCancellable) {
            posts++; release.await(); reprocessDocument(run = "d".repeat(32))
        } }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), old)
        model.prepare(); runCurrent(); model.confirm(); runCurrent()
        val nextDocument = reprocessDocument(id = "e".repeat(32)); val next = ReprocessFake()
        val owner = reprocessOwner.copy(revision = 2, backend = "http://127.0.0.1:9000")
        model.bind(owner, nextDocument, next); release.complete(Unit); advanceUntilIdle()
        assertEquals(ReprocessTarget.fromDocument(nextDocument), model.state.source)
        assertNull(model.state.result); assertNull(model.state.ticket); assertEquals(0, next.posts); model.clear()
    }
    @Test fun pausedNewRunIdentityIsRetainedOnlyForReviewCoordinatorAndHiddenForRendering() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket) = reprocessDocument(run = "d".repeat(32)).also { posts++ } }
        val model = ReprocessViewModel(); val source = ReprocessTarget.fromDocument(reprocessDocument())
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        model.pause()
        assertNull(visibleReprocessState(model, reprocessOwner, source, true, false).result)
        assertNull(visibleReprocessState(model, reprocessOwner, source, true, true).result)
        assertEquals("d".repeat(32), retainedReprocessDocument(model, reprocessOwner, source)!!.runId)
        assertNull(retainedReprocessDocument(model, reprocessOwner.copy(revision = 2), source))
        model.bind(reprocessOwner, reprocessDocument(), port)
        assertEquals(ReprocessPhase.SUCCEEDED, model.state.phase); assertEquals(1, port.posts); model.clear()
    }
    @Test fun unconfiguredOwnerDropsKnownResultAndCannotSubmitReadOrRetainIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket) = reprocessDocument(run = "d".repeat(32)).also { posts++ } }
        val model = ReprocessViewModel(); val source = ReprocessTarget.fromDocument(reprocessDocument())
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        assertNotNull(model.state.result)
        val empty = reprocessOwner.copy(backend = "")
        val rejected = ReprocessFake(); model.bind(empty, reprocessDocument(), rejected)
        model.prepare(); model.confirm(); model.recover(); advanceUntilIdle()
        assertNull(model.state.result); assertNull(model.state.source)
        assertEquals(0, rejected.prepares); assertEquals(0, rejected.posts); assertEquals(0, rejected.gets)
        assertNull(retainedReprocessDocument(model, empty, source)); assertFalse(reprocessLocksContext(model, empty, source))
        assertNull(visibleReprocessState(model, empty, source, true, true).result); model.clear()
    }
    @Test fun cancelingARecoveryReadCannotUnlockTheUncertainPost() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() {
            override suspend fun submit(ticket: ReprocessTicket): ProductDocument { posts++; throw IOException("Controlled unknown ACK") }
            override suspend fun latest(target: ReprocessTarget): ProductDocument { delay(1000); return reprocessDocument() }
        }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle(); model.recover(); runCurrent(); model.cancel()
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, model.state.phase)
        model.prepare(); model.confirm(); advanceUntilIdle(); assertEquals(1, port.posts); model.clear()
    }
}
