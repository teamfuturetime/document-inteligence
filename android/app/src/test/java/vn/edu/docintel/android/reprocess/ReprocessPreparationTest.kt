package vn.edu.docintel.android.reprocess

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryOwner

internal val reprocessOwner = LibraryOwner(1, "http://127.0.0.1:8000")
internal open class ReprocessFake : ReprocessGateway {
    var prepares = 0; var posts = 0; var gets = 0
    var latestValue = reprocessDocument()
    override fun verify() { }
    override suspend fun prepare(target: ReprocessTarget) = latestValue.also { prepares++ }
    override suspend fun submit(ticket: ReprocessTicket) = reprocessDocument(run = "d".repeat(32), status = "queued").also { posts++ }
    override suspend fun latest(target: ReprocessTarget) = latestValue.also { gets++ }
}
@OptIn(ExperimentalCoroutinesApi::class)
class ReprocessPreparationTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun preparingRequiresAGuardThenAFreshLatestReadAndExplicitConfirmationWithoutAnyPost() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReprocessFake(); val model = ReprocessViewModel()
        model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare { false }; advanceUntilIdle(); assertEquals(0, port.prepares)
        assertEquals(ReprocessIssue.NAVIGATION_BLOCKED, model.state.issue)
        model.prepare(); model.prepare(); advanceUntilIdle()
        assertEquals(1, port.prepares); assertEquals(0, port.posts)
        assertEquals(ReprocessPhase.CONFIRMING, model.state.phase)
        assertEquals(reprocessDocument().runId, model.state.ticket!!.target.runId)
        model.dismissConfirmation(); assertNull(model.state.ticket); assertEquals(ReprocessPhase.IDLE, model.state.phase)
        assertEquals(0, port.posts); model.clear()
    }
    @Test fun changedOrPendingLatestRunGoesToComparisonInsteadOfAConfirmationTicket() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (latest in listOf(reprocessDocument(run = "e".repeat(32)), reprocessDocument(status = "running"))) {
            val port = ReprocessFake().apply { latestValue = latest }; val model = ReprocessViewModel()
            model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); advanceUntilIdle()
            assertEquals(ReprocessPhase.COMPARISON, model.state.phase); assertEquals(latest, model.state.comparison)
            assertNull(model.state.ticket); assertEquals(0, port.posts); model.clear()
        }
    }
    @Test fun editsArrivingDuringPreparationPreventConfirmationAfterTheGet() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>(); var safe = true
        val port = object : ReprocessFake() { override suspend fun prepare(target: ReprocessTarget) = super.prepare(target).also { release.await() } }
        val model = ReprocessViewModel(); model.bind(reprocessOwner, reprocessDocument(), port)
        model.prepare { safe }; runCurrent(); safe = false; release.complete(Unit); advanceUntilIdle()
        assertEquals(ReprocessIssue.NAVIGATION_BLOCKED, model.state.issue); assertNull(model.state.ticket)
        assertEquals(0, port.posts); model.clear()
    }
}
