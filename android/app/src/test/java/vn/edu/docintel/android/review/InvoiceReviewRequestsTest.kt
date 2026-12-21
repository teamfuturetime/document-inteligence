package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceReviewRequestsTest {
    @Test fun tableOnlyWriteHasEmptyFieldsAndFullOrderedReplacement() {
        val base = invoiceRevisionFixture(7, "confirmed")
        val before = InvoiceDraft.initial(base.invoice!!)
        val replacement = InvoiceDraft.change(before, InvoiceAddress("quantity", before.rows.last().rowId), InvoiceEdit("1.5"))
        val body = String(InvoiceReviewRequests.save(base, emptyMap(), replacement), Charsets.UTF_8)
        assertTrue(body.contains("\"expected_revision\":7,\"expected_status\":\"confirmed\",\"fields\":{}"))
        assertTrue(body.contains("\"buyer_name\":{\"is_reviewed\":true,\"reviewed_value\":\"Persisted buyer\"}"))
        assertTrue(body.contains("\"row_id\":\"${before.rows.first().rowId}\",\"cells\":{}"))
        assertTrue(body.indexOf(before.rows.first().rowId) < body.indexOf(before.rows.last().rowId))
        assertTrue(body.contains("\"quantity\":{\"is_reviewed\":true,\"reviewed_value\":\"1.5\"}"))
        assertEquals(before, base.invoice!!.edits)
    }
    @Test fun unchangedInvoiceIsOmittedAndAnEmptyWriteIsRejected() {
        val base = invoiceRevisionFixture()
        val fields = mapOf("total_amount" to ReviewDecision(true, DocumentValue.Text("0")))
        for (edits in listOf(null, InvoiceDraft.initial(base.invoice!!))) {
            val body = String(InvoiceReviewRequests.save(base, fields, edits))
            assertFalse(body.contains("invoice_edits")); assertTrue(body.contains("\"reviewed_value\":\"0\""))
            assertThrows(IllegalArgumentException::class.java) { InvoiceReviewRequests.save(base, emptyMap(), edits) }
        }
    }
    @Test fun nullEmptyZeroAndRestorationStayDistinct() {
        val base = invoiceRevisionFixture(); val before = InvoiceDraft.initial(base.invoice!!)
        for ((raw, json) in listOf(null to "null", "" to "\"\"", "0" to "\"0\"", "001" to "\"001\"")) {
            val edits = InvoiceDraft.change(before, InvoiceAddress("buyer_name"), InvoiceEdit(raw))
            val body = String(InvoiceReviewRequests.save(base, emptyMap(), edits))
            assertTrue(body.contains("\"buyer_name\":{\"is_reviewed\":true,\"reviewed_value\":$json}"))
        }
        val restore = InvoiceDraft.change(before, InvoiceAddress("buyer_name"), null)
        assertTrue(String(InvoiceReviewRequests.save(base, emptyMap(), restore)).contains("\"header\":{}"))
        val emptyRows = before.copy(rows = emptyList())
        assertTrue(String(InvoiceReviewRequests.save(base, emptyMap(), emptyRows)).contains("\"rows\":[]"))
    }
}
