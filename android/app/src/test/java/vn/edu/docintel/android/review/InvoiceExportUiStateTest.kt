package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceDraft
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceExportUiStateTest {
    private val base = invoiceExportFixture()
    private val ready = ReviewUiState(snapshot = base, accessVerified = true)
    @Test fun completeConfirmedV2CanExportWithoutOpeningLegacyActions() {
        assertTrue(ready.canExport)
        assertFalse(base.supportsLegacyActions)
        assertFalse(ready.canConfirm)
        assertFalse(ready.canSave)
    }
    @Test fun dirtyFlatOrTableDraftCannotExport() {
        assertFalse(ready.copy(draft = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("unsaved")))).canExport)
        assertFalse(ready.copy(invoiceDraft = InvoiceDraft.initial(requireNotNull(base.invoice))).canExport)
    }
    @Test fun busyComparisonAndUnverifiedSessionKeepExportClosed() {
        for (activity in ReviewActivity.entries.filter { it != ReviewActivity.IDLE }) assertFalse(ready.copy(activity = activity).canExport)
        assertFalse(ready.copy(accessVerified = false).canExport)
        assertFalse(ready.copy(needsComparison = true).canExport)
        assertFalse(ready.copy(snapshot = null).canExport)
    }
    @Test fun validationAndHistoricalGuardsStillApply() {
        val invoice = requireNotNull(base.invoice)
        for (bad in listOf(base.copy(status = "draft"), base.copy(historical = true), base.copy(definitions = emptyList()),
            base.copy(validation = listOf(ReviewValidation("seller_name", "REQUIRED", "Required"))),
            base.copy(invoice = invoice.copy(validationKnown = false)), base.copy(invoice = invoice.copy(errors = listOf("bad"))))) {
            assertFalse(ready.copy(snapshot = bad).canExport)
        }
        assertTrue(ready.copy(snapshot = base.copy(invoice = invoice.copy(warnings = listOf("warning")))).canExport)
    }
    @Test fun legacyInvoiceAndApplicationRetainExportAdmission() {
        val v1 = reviewFixture(status = "confirmed")
        assertTrue(ready.copy(snapshot = v1).canExport)
        assertTrue(ready.copy(snapshot = v1.copy(target = v1.target.copy(documentType = "don_de_nghi"))).canExport)
    }
}
