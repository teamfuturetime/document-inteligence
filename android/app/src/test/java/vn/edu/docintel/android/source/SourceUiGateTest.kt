package vn.edu.docintel.android.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceUiGateTest {
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun previousImageIsHiddenBeforeAnyOwnerOrLifecycleEffectRuns() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val evidence = SourceEvidence.fromProduct(sourceProduct())
        val context = SourceContext(1, "http://127.0.0.1:8000", evidence.target)
        val gateway = object : SourceGateway {
            override fun verify() { }
            override suspend fun load(evidence: SourceEvidence) = TestSourceImage(evidence.target.frame)
        }
        val model = SourceViewModel()
        model.bind(context, evidence, gateway); advanceUntilIdle()
        assertNotNull(visibleSourceState(model, context, true, true).image)
        for (newContext in listOf(null, context.copy(ownerRevision = 2), context.copy(backend = "http://127.0.0.1:9999"))) {
            assertNull(visibleSourceState(model, newContext, true, true).image)
            assertNull(visibleSourceState(model, newContext, true, true).evidence)
        }
        assertNull(visibleSourceState(model, context, false, true).image)
        assertNull(visibleSourceState(model, context, true, false).image)
        // No effect or network callback was needed to hide the previous data.
        assertNotNull(model.state.image)
        model.clear()
    }
}
