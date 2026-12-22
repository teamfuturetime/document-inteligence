package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class InvoiceExportVerificationTest {
    private val base = invoiceExportFixture()
    private fun artifact(data: Any? = invoiceExportData(base)) = mapOf(
        "document_type" to "hoa_don", "schema_version" to "2.0.0", "document_id" to base.target.documentId,
        "run_id" to base.target.runId, "revision" to base.revision, "data" to data, "review_status" to "confirmed",
        "provenance" to mapOf("data_origin" to "synthetic", "prediction_source" to "model"), "exported_at" to "2026-12-21T00:00:00Z",
    )
    @Test fun acceptsCompletePersistedV2IncludingDuplicateCodesAndOptionalNulls() {
        ReviewExports.verify(artifact(), base)
        val data = invoiceExportData(base)
        assertEquals(22, data.size)
        assertEquals(0L, data["total_amount"])
        assertNull(data["cash_received"])
    }
    @Test fun rejectsAnyMissingOrExtraBusinessMemberWithoutV1Downgrade() {
        val data = invoiceExportData(base)
        for (key in data.keys) assertThrows(IOException::class.java) { ReviewExports.verify(artifact(data - key), base) }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact(data + ("row_id" to "not-in-export")), base) }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact(data.filterKeys { it in InvoiceExportHeader.flatKeys }), base) }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact() + ("schema_version" to "1.0.0"), base) }
        for (bad in listOf(null, "data", emptyList<Any>())) assertThrows(IOException::class.java) { ReviewExports.verify(artifact(bad), base) }
    }
    @Test fun rejectsUnvalidatedOrErroneousSavedInvoicesEvenWhenBytesMatch() {
        val invoice = requireNotNull(base.invoice)
        for (bad in listOf(base.copy(status = "draft"), base.copy(historical = true),
            base.copy(invoice = invoice.copy(errors = listOf("invalid total"))),
            base.copy(invoice = invoice.copy(validationKnown = false)))) {
            assertThrows(IOException::class.java) { ReviewExports.verify(artifact(), bad) }
        }
        ReviewExports.verify(artifact(), base.copy(invoice = invoice.copy(warnings = listOf("arithmetic warning"))))
    }
}
