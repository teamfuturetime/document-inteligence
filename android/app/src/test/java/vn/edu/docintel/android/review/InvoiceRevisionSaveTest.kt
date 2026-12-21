package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceRevisionSaveTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: InvoiceRevisionFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun tableOnlySaveUsesTypedGatewayAndClearsDraftOnlyAfterMatchingAck() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.editInvoice(InvoiceAddress("buyer_name"), "Updated")
        val expected = model.state.invoiceDraft
        assertTrue(model.state.canSave); assertFalse(model.state.canConfirm)
        model.save(); model.save()
        assertTrue(model.state.busy); assertTrue(model.state.dirty)
        advanceUntilIdle()
        assertEquals(1, port.invoiceSaves); assertEquals(0, port.saves)
        assertEquals(2L, model.state.snapshot!!.revision)
        assertEquals(expected, model.state.snapshot!!.invoice!!.edits)
        assertFalse(model.state.dirty); assertNull(model.state.invoiceDraft)
        assertEquals(ReviewNotice.SAVED, model.state.notice)
        assertFalse(model.state.canExport); assertNull(model.prepareExport())
    }
    @Test fun malformedSaveAckPreservesDraftAndRequiresReadOnlyRecovery() = runTest {
        val port = object : InvoiceRevisionFake() {
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?) =
                super.saveInvoice(base, changed, edits).copy(revision = base.revision)
        }
        val model = model(port)
        model.editInvoice(InvoiceAddress("buyer_name"), null)
        val draft = model.state.invoiceDraft
        model.save(); advanceUntilIdle()
        assertEquals(draft, model.state.invoiceDraft)
        assertEquals(1L, model.state.snapshot!!.revision)
        assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue)
        assertTrue(model.state.needsComparison)
        model.save(); advanceUntilIdle(); assertEquals(1, port.invoiceSaves)
    }
    @Test fun confirmedSnapshotRequiresExplicitReopenWithExpectedStatus() = runTest {
        val port = InvoiceRevisionFake(invoiceRevisionFixture(status = "confirmed")); val model = model(port)
        model.editInvoiceFlat("invoice_number", "00042")
        model.save(); advanceUntilIdle(); assertEquals(0, port.invoiceSaves)
        model.save(true); advanceUntilIdle()
        assertEquals(1, port.invoiceSaves); assertEquals("draft", model.state.snapshot!!.status)
        assertEquals(2L, model.state.snapshot!!.revision); assertFalse(model.state.dirty)
    }
}
