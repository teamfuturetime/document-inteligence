package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportLaunchFailureTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun unavailableChooserIsReportedLocallyAndDoesNotBlockAnExplicitNewAttempt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(reviewFixture(status = "confirmed")); val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.requestExport(); val id = model.exportRequest!!.id
        assertTrue(model.markExportLaunched(id))
        model.exportLaunchFailed(id)
        assertFalse(model.hasPendingExport); assertNull(model.exportRequest); assertNull(model.state.exported)
        assertEquals(ReviewIssue.REJECTED, model.state.issue)
        assertTrue(model.state.accessVerified); assertTrue(model.state.canExport)
        model.requestExport(); val next = model.exportRequest!!.id
        assertNotEquals(id, next)
        model.exportLaunchFailed(id)
        assertEquals(next, model.exportRequest?.id)
        advanceUntilIdle()
        assertEquals(1, port.reads); assertEquals(0, port.exports)
        assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
}
