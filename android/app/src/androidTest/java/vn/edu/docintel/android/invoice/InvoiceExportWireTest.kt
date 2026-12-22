package vn.edu.docintel.android.invoice

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

/** Native Android JsonReader + actual canonical HTTP exports; synthetic seeds, no OCR. */
class InvoiceExportWireTest {
    @Test fun fullV2ResponseMatchesSavedHeaderAndEditedRowOrderWithoutNormalization() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed()
            val before = session.stats()
            val bytes = session.gateway(base).export(base)
            try {
                assertArrayEquals(bytes, session.captured(base))
                ReviewJson.export(bytes, base)
                val data = JSONObject(String(bytes, Charsets.UTF_8)).getJSONObject("data")
                assertEquals("Bên mua đã lưu 🛒", data.getString("buyer_name"))
                assertEquals("001000", data.getString("seller_tax_id"))
                assertEquals(0L, data.getLong("total_amount")); assertTrue(data.isNull("cash_received"))
                val items = data.getJSONArray("items")
                assertEquals(2, items.length())
                assertEquals("2.00", items.getJSONObject(0).getString("quantity"))
                assertEquals("1.5", items.getJSONObject(1).getString("quantity"))
                for (index in 0 until items.length()) {
                    val row = items.getJSONObject(index)
                    assertEquals(index + 1, row.getInt("line_no")); assertEquals("001", row.getString("product_code"))
                    assertFalse(row.has("row_id")); assertEquals(0L, row.getLong("discount_amount"))
                }
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { bytes.fill(0) }
        }
    }
    @Test fun nativeReaderRejectsMalformedAndAmbiguousJsonDespiteOtherwiseValidPayload() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed()
            val bytes = session.gateway(base).export(base)
            try {
                val text = String(bytes, Charsets.UTF_8)
                for (bad in listOf(text.dropLast(1), text + "{}", text.replaceFirst("{", "{\"schema_version\":\"2.0.0\","),
                    text.replaceFirst("\"revision\":${base.revision}", "\"revision\":${base.revision}.0"), "[]", "null")) {
                    assertNotEquals("Mutation oracle must change bytes", text, bad)
                    assertThrows(IOException::class.java) { ReviewJson.export(bad.toByteArray(), base) }
                }
            } finally { bytes.fill(0) }
        }
    }
}
