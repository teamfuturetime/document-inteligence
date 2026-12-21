package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceRevisionConflictTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: InvoiceRevisionFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun conflictReadsOnceAndKeepsFullLocalTableOnlyAfterManualChoice() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.removeInvoiceRow(model.state.snapshot!!.invoice!!.rows.first().rowId)
        model.editInvoice(InvoiceAddress("buyer_name"), "Local buyer")
        val local = model.state.invoiceDraft
        port.value = port.value.copy(revision = 2, invoice = port.value.invoice!!.copy(edits =
            InvoiceDraft.change(InvoiceDraft.initial(port.value.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit("Web buyer"))))
        model.save(); advanceUntilIdle()
        assertEquals(2, port.reads); assertEquals(1, port.invoiceSaves)
        assertEquals(local, model.state.comparison!!.localInvoice)
        assertEquals(1L, model.state.snapshot!!.revision); assertFalse(model.state.canSave)
        model.keepLocalAfterComparison()
        assertEquals(2L, model.state.snapshot!!.revision); assertEquals(local, model.state.invoiceDraft)
        assertEquals(1, port.invoiceSaves)
        model.save(); advanceUntilIdle()
        assertEquals(2, port.invoiceSaves); assertEquals(3L, model.state.snapshot!!.revision)
        assertEquals(local, model.state.snapshot!!.invoice!!.edits); assertFalse(model.state.dirty)
    }
    @Test fun adoptingServerClearsBothDraftKindsWithoutAnotherWrite() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.editInvoiceFlat("invoice_number", "Local 001")
        model.addInvoiceRow()
        port.value = invoiceRevisionFixture(revision = 2)
        model.save(); advanceUntilIdle(); model.useServerAfterComparison()
        assertEquals(port.value, model.state.snapshot); assertFalse(model.state.dirty)
        assertNull(model.state.invoiceDraft); assertTrue(model.state.draft.isEmpty())
        assertEquals(1, port.invoiceSaves); assertEquals(0, port.invoiceConfirms)
    }
    @Test fun newRunCannotReceiveLocalRowsFromOldRun() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.addInvoiceRow()
        port.value = port.value.copy(target = port.value.target.copy(runId = "f".repeat(32)))
        model.save(); advanceUntilIdle()
        assertFalse(model.state.comparison!!.sameRun)
        model.keepLocalAfterComparison(); assertNotEquals(port.value.target, model.state.snapshot!!.target)
        model.useServerAfterComparison()
        assertEquals(port.value.target, model.state.snapshot!!.target); assertFalse(model.state.dirty)
        assertEquals(1, port.invoiceSaves)
    }
}
