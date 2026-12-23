package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceCellNavigationContextTest {
    @After fun reset() = Dispatchers.resetMain()

    @Test fun navigationIsReadOnlyAndStaleRequestsFailAfterDraftSnapshotOrContextChanges() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(invoiceRevisionFixture()); val model = ReviewViewModel()
        model.bind("A:backend", port.value.target, port); advanceUntilIdle()
        val base = model.state.snapshot!!
        val first = base.invoice!!.rows.first().rowId
        for ((column, value) in listOf("quantity" to "1.5", "product_code" to "001", "unit_price" to "0", "unit" to ""))
            model.editInvoice(InvoiceAddress(column, first), value)
        model.editInvoice(InvoiceAddress("product_name", first), null)
        val state = model.state
        val payload = InvoiceReviewRequests.save(base, state.draft, state.invoiceDraft)
        val rows = state.invoiceDraft!!.rows.map { it.rowId }
        var cell: InvoiceAddress? = null
        repeat(10) { cell = InvoiceCellNavigation.move(rows, cell) }
        assertSame(state, model.state)
        assertArrayEquals(payload, InvoiceReviewRequests.save(base, model.state.draft, model.state.invoiceDraft))
        val deleted = model.invoiceCellNavigationGuard()
        model.removeInvoiceRow(first); assertFalse(deleted())
        model.invoiceUndoAction()(); assertFalse(deleted())
        val discarded = model.invoiceCellNavigationGuard(); model.discard(); assertFalse(discarded())
        val paused = model.invoiceCellNavigationGuard(); model.pause(); assertFalse(paused())
        model.bind("A:backend", base.target, port); advanceUntilIdle(); assertFalse(paused())
        val reloaded = model.invoiceCellNavigationGuard(); model.reload(); assertFalse(reloaded())
        advanceUntilIdle(); assertFalse(reloaded())
        val owner = model.invoiceCellNavigationGuard()
        model.bind("B:new-backend", base.target, port); advanceUntilIdle(); assertFalse(owner())
        val run = model.invoiceCellNavigationGuard()
        port.value = port.value.copy(target = base.target.copy(runId = "f".repeat(32)))
        model.bind("B:new-backend", port.value.target, port); advanceUntilIdle(); assertFalse(run())
        assertEquals(0, port.saves); assertEquals(0, port.confirms); assertEquals(0, port.exports)
    }

    @Test fun busyUncertainWriteAndReadOnlySnapshotsCannotNavigate() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReviewFake(invoiceRevisionFixture()) {
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                saves++; throw java.io.IOException("controlled lost ACK")
            }
        }
        val model = ReviewViewModel(); model.bind("A", port.value.target, port); advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"), "Draft")
        val old = model.invoiceCellNavigationGuard()
        model.save(); assertFalse(old()); assertFalse(model.invoiceCellNavigationGuard()())
        advanceUntilIdle()
        assertTrue(model.state.needsComparison); assertFalse(model.invoiceCellNavigationGuard()())
        assertEquals(1, port.saves); assertEquals(0, port.confirms); assertEquals(0, port.exports)
        model.clear(); assertFalse(old())
        port.value = port.value.copy(historical = true)
        model.bind("B", port.value.target, port); advanceUntilIdle()
        assertFalse(model.invoiceCellNavigationGuard()())
    }
}
