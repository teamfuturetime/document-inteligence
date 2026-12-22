package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

class InvoiceExportMoneyPrecisionTest {
    @Test fun maximumMoneyAndFullPrecisionQuantityRemainPersistedValuesWithoutArithmeticReconstruction() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed()
            val max = 9_007_199_254_740_991L
            val quantity = "1234567890123456.12345678"
            val invoice = requireNotNull(base.invoice)
            var edits = InvoiceDraft.initial(invoice)
            for (key in listOf("subtotal", "cash_received")) edits = InvoiceDraft.change(edits, InvoiceAddress(key), InvoiceEdit(max.toString()))
            val row = invoice.rows.first().rowId
            for (key in listOf("unit_price", "line_amount")) edits = InvoiceDraft.change(edits, InvoiceAddress(key, row), InvoiceEdit(max.toString()))
            edits = InvoiceDraft.change(edits, InvoiceAddress("quantity", row), InvoiceEdit(quantity))
            val gateway = session.gateway(base)
            val saved = gateway.saveInvoice(base, emptyMap(), edits)
            assertTrue(saved.valid); assertTrue(requireNotNull(saved.invoice).warnings.isNotEmpty())
            val confirmed = gateway.confirmInvoice(saved)
            val before = session.stats()
            val bytes = gateway.export(confirmed)
            try {
                ReviewJson.export(bytes, confirmed); assertArrayEquals(bytes, session.captured(confirmed))
                val data = JSONObject(String(bytes, Charsets.UTF_8)).getJSONObject("data")
                assertEquals(max, data.getLong("subtotal")); assertEquals(max, data.getLong("cash_received"))
                assertEquals(0L, data.getLong("total_amount"))
                val item = data.getJSONArray("items").getJSONObject(0)
                assertEquals(max, item.getLong("unit_price")); assertEquals(max, item.getLong("line_amount"))
                assertEquals(quantity, item.get("quantity")); assertEquals("001", item.getString("product_code"))
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { bytes.fill(0) }
        }
    }
}
