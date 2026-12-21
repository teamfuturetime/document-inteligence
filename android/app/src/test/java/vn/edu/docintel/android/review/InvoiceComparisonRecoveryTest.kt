package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceComparisonRecoveryTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun failedComparisonGetKeepsDraftAndOnlyExplicitGetCanResumeRecovery() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var offline = false
        val port = object : InvoiceRevisionFake() {
            override suspend fun load(): ReviewSnapshot {
                if (offline) { reads++; throw IOException("Controlled read failure") }
                return super.load()
            }
        }
        val model = ReviewViewModel(); model.bind("owner", port.value.target, port); advanceUntilIdle()
        model.addInvoiceRow(); val draft = model.state.invoiceDraft
        port.value = port.value.copy(revision = 2); offline = true
        model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.CONFLICT, model.state.issue); assertTrue(model.state.needsComparison)
        assertNull(model.state.comparison); assertEquals(draft, model.state.invoiceDraft)
        assertFalse(model.state.busy); assertFalse(model.state.canSave)
        model.save(); model.confirm(); advanceUntilIdle()
        assertEquals(1, port.invoiceSaves); assertEquals(2, port.reads)
        offline = false; advanceUntilIdle(); assertEquals(2, port.reads)
        model.reload(); advanceUntilIdle()
        assertEquals(3, port.reads); assertEquals(draft, model.state.comparison!!.localInvoice)
        model.useServerAfterComparison(); assertFalse(model.state.dirty)
        assertEquals(1, port.invoiceSaves)
    }
    @Test fun comparisonAgainstConfirmedRevisionStillRequiresExplicitReopening() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = InvoiceRevisionFake(); val model = ReviewViewModel()
        model.bind("owner", port.value.target, port); advanceUntilIdle()
        model.addInvoiceRow()
        port.value = port.value.copy(revision = 2, status = "confirmed")
        model.save(); advanceUntilIdle(); model.keepLocalAfterComparison()
        assertTrue(model.state.snapshot!!.confirmed); assertTrue(model.state.dirty)
        model.save(); advanceUntilIdle(); assertEquals(1, port.invoiceSaves)
        model.save(true); advanceUntilIdle()
        assertEquals(2, port.invoiceSaves); assertEquals(3L, model.state.snapshot!!.revision)
        assertFalse(model.state.snapshot!!.confirmed); assertFalse(model.state.dirty)
    }
}
