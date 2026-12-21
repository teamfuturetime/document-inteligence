package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceMergePreservationTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: InvoiceRevisionFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun flatOnlyConflictKeepsNewServerTableWhenInvoiceEditsWereNotChangedLocally() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.editInvoiceFlat("invoice_number", "00044")
        val web = InvoiceDraft.change(InvoiceDraft.initial(port.value.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit("Web buyer"))
            .let { it.copy(rows = it.rows.reversed()) }
        port.value = port.value.copy(revision = 2, invoice = port.value.invoice!!.copy(edits = web))
        model.save(); advanceUntilIdle(); model.keepLocalAfterComparison()
        assertNull(model.state.invoiceDraft)
        model.save(); advanceUntilIdle()
        assertEquals(web, model.state.snapshot!!.invoice!!.edits)
        assertEquals(DocumentValue.Text("00044"), model.state.snapshot!!.effective["invoice_number"])
        assertEquals(3L, model.state.snapshot!!.revision); assertFalse(model.state.dirty)
        assertEquals(2, port.invoiceSaves)
    }
    @Test fun tableOnlyConflictKeepsNewServerFlatFieldsInsteadOfSendingStaleCopies() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.editInvoice(InvoiceAddress("buyer_name"), null)
        val local = model.state.invoiceDraft
        val decision = ReviewDecision(true, DocumentValue.Text("Web seller"))
        port.value = port.value.copy(revision = 2, decisions = port.value.decisions + ("seller_name" to decision),
            effective = port.value.effective + ("seller_name" to decision.value))
        model.save(); advanceUntilIdle(); model.keepLocalAfterComparison()
        assertTrue(model.state.draft.isEmpty()); assertEquals(local, model.state.invoiceDraft)
        model.save(); advanceUntilIdle()
        assertEquals(decision, model.state.snapshot!!.decisions["seller_name"])
        assertEquals(decision.value, model.state.snapshot!!.effective["seller_name"])
        assertEquals(local, model.state.snapshot!!.invoice!!.edits)
        assertEquals(3L, model.state.snapshot!!.revision)
    }
}
