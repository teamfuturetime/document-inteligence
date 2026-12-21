package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceSearchContextTest {
    @After fun reset() = Dispatchers.resetMain()

    @Test fun staleFocusIsRejectedAfterDiscardPauseReloadAndAnyBindingChange() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(invoiceRevisionFixture())
        val model = ReviewViewModel()
        model.bind("owner:backend", port.value.target, port); advanceUntilIdle()
        val initial = model.invoiceSearchGuard(); assertTrue(initial())
        val generation = model.invoiceSearchGeneration
        model.discard()
        assertFalse(initial()); assertTrue(model.invoiceSearchGeneration > generation)
        val beforePause = model.invoiceSearchGuard()
        model.pause(); assertFalse(beforePause())
        model.bind("owner:backend", port.value.target, port); advanceUntilIdle()
        assertFalse(beforePause()); assertTrue(model.invoiceSearchGuard()())
        val beforeReload = model.invoiceSearchGuard()
        model.reload(); assertFalse(beforeReload()); advanceUntilIdle(); assertFalse(beforeReload())
        for (key in listOf("new-owner:backend", "new-owner:new-backend")) {
            val old = model.invoiceSearchGuard()
            model.bind(key, port.value.target, port); advanceUntilIdle()
            assertFalse(old()); assertTrue(model.invoiceSearchGuard()())
        }
        val beforeRun = model.invoiceSearchGuard()
        port.value = port.value.copy(target = port.value.target.copy(runId = "f".repeat(32)))
        model.bind("new-owner:new-backend", port.value.target, port); advanceUntilIdle()
        assertFalse(beforeRun())
        val beforeClear = model.invoiceSearchGuard(); model.clear(); assertFalse(beforeClear())
        assertEquals(0, port.saves); assertEquals(0, port.confirms); assertEquals(0, port.exports)
    }

    @Test fun editAndDeletionInvalidateQueuedFocusAndSearchNeverChangesSavePayload() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(invoiceRevisionFixture()); val model = ReviewViewModel()
        model.bind("owner", port.value.target, port); advanceUntilIdle()
        val base = model.state.snapshot!!; val address = InvoiceAddress("product_code", base.invoice!!.rows.first().rowId)
        val stale = model.invoiceSearchGuard()
        model.editInvoice(address, "001")
        assertFalse(stale())
        val edits = model.state.invoiceDraft!!
        val state = model.state
        repeat(5) {
            val matches = InvoiceRowSearch.matches(base.invoice!!, edits, "001")
            assertEquals(address, InvoiceRowSearch.next(matches, null))
        }
        assertSame(state, model.state)
        assertSame(edits, model.state.invoiceDraft)
        val afterEdit = model.invoiceSearchGuard(); assertTrue(afterEdit())
        model.removeInvoiceRow(address.rowId!!); assertFalse(afterEdit())
        assertTrue(InvoiceRowSearch.matches(base.invoice!!, model.state.invoiceDraft!!, "001").isEmpty())
        assertEquals(1, port.reads); assertEquals(0, port.saves); assertEquals(0, port.confirms); assertEquals(0, port.exports)
    }
}
