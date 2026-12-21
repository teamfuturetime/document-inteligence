package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceDraft

class InvoiceWriteEligibilityTest {
    @Test fun incompleteOrHistoricalInvoiceSchemaNeverOpensTypedWriteGates() {
        val base = invoiceRevisionFixture()
        for (invalid in listOf(base.copy(historical = true), base.copy(definitions = base.definitions.dropLast(1)),
            base.copy(definitions = base.definitions + base.definitions.first()),
            base.copy(definitions = base.definitions.map { if (it.id == "currency") it.copy(id = "unknown") else it }))) {
            assertFalse(InvoiceReviewRequests.supports(invalid))
            val state = ReviewUiState(snapshot = invalid, accessVerified = true)
            assertFalse(state.canConfirm)
            assertFalse(state.copy(invoiceDraft = InvoiceDraft.add(InvoiceDraft.initial(base.invoice!!))).canSave)
            assertThrows(IllegalArgumentException::class.java) { InvoiceReviewRequests.revision(invalid) }
        }
        assertTrue(ReviewUiState(snapshot = base, accessVerified = true).canConfirm)
        assertFalse(ReviewUiState(snapshot = base, accessVerified = true).canExport)
    }
}
