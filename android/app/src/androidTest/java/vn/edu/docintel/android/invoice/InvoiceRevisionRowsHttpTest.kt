package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewDecision
import vn.edu.docintel.android.upload.DocumentValue

/** Raw decisions and ordered identities roundtrip through actual authenticated SQLite. */
class InvoiceRevisionRowsHttpTest {
    @Test fun orderedDuplicateCodesAndRawNullEmptyZeroSurviveFlatOnlySave() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val original = session.detail(); val gateway = session.gateway(original.target)
            var edits = InvoiceEdits(emptyMap(), emptyList())
            repeat(2) {
                edits = InvoiceDraft.add(edits)
                val id = edits.rows.last().rowId
                edits = InvoiceDraft.change(edits, InvoiceAddress("product_code", id), InvoiceEdit("001"))
                edits = InvoiceDraft.change(edits, InvoiceAddress("quantity", id), InvoiceEdit("1.5"))
                edits = InvoiceDraft.change(edits, InvoiceAddress("unit_price", id), InvoiceEdit("0"))
            }
            edits = edits.copy(rows = edits.rows.reversed())
            edits = InvoiceDraft.change(edits, InvoiceAddress("buyer_name"), InvoiceEdit(null))
            edits = InvoiceDraft.change(edits, InvoiceAddress("buyer_address"), InvoiceEdit(""))
            edits = InvoiceDraft.change(edits, InvoiceAddress("service_fee"), InvoiceEdit("9007199254740991999.123456"))
            val saved = gateway.saveInvoice(original, emptyMap(), edits)
            assertEquals(edits, saved.invoice!!.edits)
            assertEquals(edits.rows.map { it.rowId }, saved.invoice!!.rows.map { it.rowId })
            saved.invoice!!.rows.forEach {
                assertEquals(DocumentValue.Text("001"), it.values["product_code"])
                assertEquals(DocumentValue.Text("1.5"), it.values["quantity"])
                assertEquals(DocumentValue.Integer(0), it.values["unit_price"])
            }
            assertEquals(DocumentValue.Missing, saved.invoice!!.header["buyer_name"])
            assertEquals(DocumentValue.Missing, saved.invoice!!.header["buyer_address"])
            assertEquals(DocumentValue.Text("9007199254740991999.123456"), saved.invoice!!.header["service_fee"])
            val flat = gateway.saveInvoice(saved, mapOf("invoice_number" to ReviewDecision(true, DocumentValue.Text("00042"))), null)
            assertEquals(edits, flat.invoice!!.edits)
            assertEquals(DocumentValue.Text("00042"), flat.effective["invoice_number"])
            val restored = InvoiceDraft.change(InvoiceDraft.initial(flat.invoice!!), InvoiceAddress("buyer_name"), null)
            val final = gateway.saveInvoice(flat, emptyMap(), restored)
            assertFalse(final.invoice!!.edits!!.header.containsKey("buyer_name"))
            assertEquals(original.invoice!!.machine, final.invoice!!.machine)
            assertEquals(final, gateway.load())
        }
    }
    @Test fun deletingAllRowsPersistsAnEmptyTableInsteadOfFallingBackToMachineRows() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val original = session.detail(); val gateway = session.gateway(original.target)
            val one = InvoiceDraft.add(InvoiceEdits(emptyMap(), emptyList()))
            val saved = gateway.saveInvoice(original, emptyMap(), one)
            val before = session.stats()
            val empty = gateway.saveInvoice(saved, emptyMap(), InvoiceEdits(emptyMap(), emptyList()))
            assertTrue(empty.invoice!!.rows.isEmpty()); assertTrue(empty.invoice!!.edits!!.rows.isEmpty())
            assertEquals(original.invoice!!.machine, empty.invoice!!.machine)
            assertEquals(empty, gateway.load())
            val after = session.stats()
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("events") + 1, after.getInt("events"))
            assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
        }
    }
}
