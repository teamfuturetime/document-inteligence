package vn.edu.docintel.android.source

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceViewModelTest {
    private val evidence = SourceEvidence.fromProduct(sourceProduct())
    private fun context(owner: Long = 1) = SourceContext(owner, "http://127.0.0.1:8000", evidence.target)
    @After fun resetMain() = Dispatchers.resetMain()
    private fun dispatcher(scope: TestScope) { Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler)) }
    private open class Gateway : SourceGateway {
        var loads = 0
        val images = mutableListOf<TestSourceImage>()
        override fun verify() { }
        override suspend fun load(evidence: SourceEvidence): SourceImage {
            loads++
            return TestSourceImage(evidence.target.frame).also { images.add(it) }
        }
    }
    @Test fun sameContextDoesNotReloadAndPauseHidesThenClosesItsRamOwnership() = runTest {
        dispatcher(this); val gateway = Gateway(); val model = SourceViewModel()
        model.bind(context(), evidence, gateway); advanceUntilIdle()
        assertEquals(SourcePhase.READY, model.state.phase)
        val image = model.state.image
        model.bind(context(), evidence, gateway); advanceUntilIdle(); assertEquals(1, gateway.loads)
        model.pause(); assertNull(model.state.image); assertNull(model.state.evidence)
        assertEquals(1, gateway.images.first().closes); assertEquals(SourcePhase.PAUSED, model.state.phase)
        model.bind(context(), evidence, gateway); advanceUntilIdle(); assertEquals(2, gateway.loads)
        assertNotSame(image, model.state.image); model.clear(); assertEquals(1, gateway.images.last().closes)
    }
    @Test fun noncooperativeLateResultsCannotCrossOwnerAndAreClosed() = runTest {
        dispatcher(this); val release = CompletableDeferred<Unit>()
        val old = object : Gateway() {
            override suspend fun load(evidence: SourceEvidence): SourceImage = withContext(NonCancellable) { release.await(); super.load(evidence) }
        }
        val next = Gateway(); val model = SourceViewModel()
        model.bind(context(1), evidence, old); runCurrent()
        model.bind(context(2), evidence, next); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertSame(next.images.single(), model.state.image); assertEquals(1, old.images.single().closes)
        model.clear()
    }
    @Test fun timeoutAndFailureRequireExplicitRetryAndNeverAutoLoop() = runTest {
        dispatcher(this); var fail = true
        val gateway = object : Gateway() {
            override suspend fun load(evidence: SourceEvidence): SourceImage { if (fail) throw IOException("Controlled"); return super.load(evidence) }
        }
        val model = SourceViewModel(50)
        model.bind(context(), evidence, gateway); advanceUntilIdle()
        assertEquals(SourcePhase.ERROR, model.state.phase)
        fail = false; model.bind(context(), evidence, gateway); advanceUntilIdle(); assertEquals(0, gateway.loads)
        model.retry(); advanceUntilIdle(); assertEquals(SourcePhase.READY, model.state.phase); model.clear()
        val slow = object : Gateway() { override suspend fun load(evidence: SourceEvidence): SourceImage { delay(100); return super.load(evidence) } }
        model.bind(context(), evidence, slow); advanceUntilIdle()
        assertEquals(SourceIssue.TIMEOUT, model.state.issue); assertNull(model.state.image); assertEquals(0, slow.loads)
        model.clear()
    }
    @Test fun staleLeaseErasesBindingInsteadOfRetryingUnderAnotherSession() = runTest {
        dispatcher(this)
        val client = sourceClient(); val stale = client.lease(); client.forget()
        val gateway = object : Gateway() { override fun verify() { client.verify(stale, 0) } }
        val model = SourceViewModel()
        model.bind(context(), evidence, gateway); advanceUntilIdle()
        assertEquals(SourceIssue.AUTHENTICATION, model.state.issue)
        assertFalse(model.isBoundTo(context())); model.retry(); advanceUntilIdle(); assertEquals(0, gateway.loads)
        assertNull(model.state.evidence); model.clear()
    }
}
