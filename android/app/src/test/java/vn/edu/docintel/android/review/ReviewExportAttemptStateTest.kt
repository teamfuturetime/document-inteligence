package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportAttemptStateTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun cancelingANewChooserCannotKeepThePreviousAttemptsSuccessReceipt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(invoiceExportFixture()); val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.prepareExport(); model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify() }
        }); advanceUntilIdle()
        assertNotNull(model.state.exported); assertEquals(ReviewNotice.EXPORTED, model.state.notice)
        model.requestExport(); val id = model.exportRequest!!.id
        assertNull("A new attempt cannot present the previous receipt as its result", model.state.exported)
        assertNull(model.state.notice)
        model.acceptExportResult(id, null) { fail("Cancel must remain local") }
        advanceUntilIdle()
        assertNull(model.state.exported); assertNull(model.state.notice)
        assertEquals(1, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }
    @Test fun anExplicitNewAttemptClearsOldErrorWithoutRetryingNetworkActivity() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(invoiceExportFixture()); val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.prepareExport(); model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { throw IOException("controlled failure") }
        }); advanceUntilIdle()
        assertEquals(ReviewIssue.CONNECTION, model.state.issue)
        val reads = port.reads
        model.requestExport(); advanceUntilIdle()
        assertNull(model.state.issue); assertNull(model.state.exported); assertNull(model.state.notice)
        assertEquals(reads, port.reads); assertEquals(1, port.exports)
    }
}
