package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceSaveAdmissionTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun oversizedUtf8PayloadNeverCallsGatewayAndKeepsEveryDraftValue() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = InvoiceRevisionFake(); val model = ReviewViewModel()
        model.bind("owner", port.value.target, port); advanceUntilIdle()
        repeat(20) {
            model.addInvoiceRow()
            model.editInvoice(InvoiceAddress("product_name", model.state.invoiceDraft!!.rows.last().rowId), "\uD840\uDC00".repeat(2048))
        }
        val draft = model.state.invoiceDraft
        model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.PAYLOAD_TOO_LARGE, model.state.issue)
        assertEquals(draft, model.state.invoiceDraft)
        assertFalse(model.state.needsComparison); assertFalse(model.state.busy)
        assertTrue(model.state.canEditInvoice); assertEquals(0, port.invoiceSaves)
        model.discard(); assertNull(model.state.issue); assertFalse(model.state.dirty)
    }
    @Test fun invalidEncodingIsNotMisreportedAsAnUnknownCommit() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = InvoiceRevisionFake(); val model = ReviewViewModel()
        model.bind("owner", port.value.target, port); advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"), "\uD800")
        model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.INVALID_EDIT, model.state.issue)
        assertTrue(model.state.dirty); assertFalse(model.state.needsComparison)
        assertEquals(0, port.invoiceSaves)
    }
}
