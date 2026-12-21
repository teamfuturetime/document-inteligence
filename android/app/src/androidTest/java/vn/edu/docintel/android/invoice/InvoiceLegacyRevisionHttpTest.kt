package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.upload.DocumentValue

/** Seeded v1 prediction, actual HTTP save/confirm/export and persisted SQLite receipts. */
class InvoiceLegacyRevisionHttpTest {
    @Test fun v1SaveConfirmAndPersistedJsonExportStillPreserveZero() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val http = ReviewHttp(session.endpoint, session.client, session.lease)
            val bytes = http.exchange("GET", http.uri("/api/v1/documents/" + "a".repeat(32)), byteArrayOf(), CallCancellation())
            val original = try { ReviewJson.snapshot(bytes) } finally { bytes.fill(0) }
            assertNull(original.invoice); assertTrue(original.supportsLegacyActions)
            val gateway = session.gateway(original.target); val before = session.stats()
            val exports = session.stats("/__invoice219/stats")
            val changes = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Synthetic v1 ${original.revision}")),
                "total_amount" to ReviewDecision(true, DocumentValue.Integer(0)))
            val saved = gateway.save(original, changes)
            assertEquals(original.revision + 1, saved.revision); assertFalse(saved.confirmed)
            assertEquals(original.machine, saved.machine); assertEquals(DocumentValue.Integer(0), saved.effective["total_amount"])
            val confirmed = gateway.confirm(saved)
            assertTrue(confirmed.confirmed); assertEquals(saved.revision, confirmed.revision)
            val output = gateway.export(confirmed)
            try {
                ReviewJson.export(output, confirmed)
                val json = JSONObject(String(output, Charsets.UTF_8))
                assertEquals(0L, json.getJSONObject("data").getLong("total_amount"))
                assertEquals(confirmed.target.runId, json.getString("run_id"))
                assertEquals(confirmed.revision, json.getLong("revision"))
            } finally { output.fill(0) }
            val after = session.stats(); val exported = session.stats("/__invoice219/stats")
            assertEquals(before.getInt("document_writes") + 2, after.getInt("document_writes"))
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("events") + 3, after.getInt("events"))
            assertEquals(exports.getInt("export_gets") + 1, exported.getInt("export_gets"))
            assertEquals(exports.getInt("export_events") + 1, exported.getInt("export_events"))
        }
    }
}
