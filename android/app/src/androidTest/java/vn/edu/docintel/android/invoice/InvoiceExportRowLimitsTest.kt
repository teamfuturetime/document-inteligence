package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewJson

/** Canonical persisted row boundaries over real HTTP, no OCR and no generated export JSON. */
class InvoiceExportRowLimitsTest {
    private fun rows(count: Int) = List(count) { index ->
        InvoiceEditedRow((index + 1).toString(16).padStart(32, '0'), mapOf(
            "product_code" to InvoiceEdit("001"), "quantity" to InvoiceEdit("1.5"),
        ))
    }
    @Test fun emptyPersistedTableExportsAnEmptyArrayWithoutInventingRows() = verifyCount(0)
    @Test fun twoHundredRowsKeepEveryDuplicateCodeQuantityAndFinalLineNumber() = verifyCount(200)

    private fun verifyCount(count: Int) = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed()
            val gateway = session.gateway(base)
            val saved = gateway.saveInvoice(base, emptyMap(), InvoiceEdits(emptyMap(), rows(count)))
            assertTrue(saved.valid)
            val confirmed = gateway.confirmInvoice(saved)
            val before = session.stats(); val counts = session.stats("/__invoice219/stats")
            val bytes = gateway.export(confirmed)
            try {
                assertArrayEquals(bytes, session.captured(confirmed)); ReviewJson.export(bytes, confirmed)
                val items = JSONObject(String(bytes, Charsets.UTF_8)).getJSONObject("data").getJSONArray("items")
                assertEquals(count, items.length())
                for (index in 0 until count) {
                    val row = items.getJSONObject(index)
                    assertEquals(index + 1, row.getInt("line_no")); assertEquals("001", row.getString("product_code"))
                    assertEquals("1.5", row.getString("quantity")); assertTrue(row.isNull("unit_price")); assertFalse(row.has("row_id"))
                }
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
                assertEquals(counts.getInt("export_gets") + 1, session.stats("/__invoice219/stats").getInt("export_gets"))
            } finally { bytes.fill(0) }
        }
    }
    @Test fun row201CannotBypassTheExistingRequestBoundaryOrCreateAnyServerWrite() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed(); val before = session.stats(); val counts = session.stats("/__invoice219/stats")
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { session.gateway(base).saveInvoice(base, emptyMap(), InvoiceEdits(emptyMap(), rows(201))) }
            }
            val after = session.stats()
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertEquals(counts.getInt("export_gets"), session.stats("/__invoice219/stats").getInt("export_gets"))
        }
    }
}
