package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceUnknownAckTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun lostSaveAckAllowsGetButNeverAdoptsOrReplaysWithoutManualDecision() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : InvoiceRevisionFake() {
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                super.saveInvoice(base, changed, edits)
                throw IOException("Controlled ACK delivery loss after commit")
            }
        }
        val model = ReviewViewModel(); model.bind("owner", port.value.target, port); advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"), "Committed")
        model.editInvoiceFlat("invoice_number", "0009")
        val draft = model.state.invoiceDraft
        model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue)
        model.save(); model.confirm(); advanceUntilIdle(); assertEquals(1, port.invoiceSaves)
        model.reload(); advanceUntilIdle()
        assertEquals(2, port.reads); assertEquals(1L, model.state.snapshot!!.revision)
        assertEquals(draft, model.state.invoiceDraft)
        assertEquals(2L, model.state.comparison!!.latest.revision)
        model.keepLocalAfterComparison()
        assertEquals(2L, model.state.snapshot!!.revision)
        assertFalse("An already persisted draft must not create another revision", model.state.dirty)
        assertEquals(1, port.invoiceSaves); assertEquals(0, port.invoiceConfirms)
    }
    @Test fun pauseDuringUncertainSavePreservesDraftAndRequiresManualRecovery() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : InvoiceRevisionFake() {
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                super.saveInvoice(base, changed, edits)
                kotlinx.coroutines.awaitCancellation()
            }
        }
        val model = ReviewViewModel(); model.bind("owner", port.value.target, port); advanceUntilIdle()
        model.addInvoiceRow(); val draft = model.state.invoiceDraft
        model.save(); runCurrent(); model.pause()
        assertFalse(model.state.accessVerified); assertEquals(draft, model.state.invoiceDraft)
        model.bind("owner", port.value.target, port); advanceUntilIdle()
        assertEquals(1L, model.state.snapshot!!.revision); assertNotNull(model.state.comparison)
        assertEquals(draft, model.state.invoiceDraft)
        model.useServerAfterComparison(); assertFalse(model.state.dirty)
        assertEquals(1, port.invoiceSaves)
    }
}
