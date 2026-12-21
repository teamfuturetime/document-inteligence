package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewJson
import vn.edu.docintel.android.review.ReviewNotice

/** Actual app/Library/DocumentsUI export for both legacy types; all data is explicitly seeded. */
class InvoiceExportV1CompatibilityTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    @Test fun localV1InvoiceKeepsItsFiveFieldsAndBytePreservingSystemDownload() = roundtrip("a".repeat(32), "hoa_don", 5)
    @Test fun v1ApplicationKeepsAllSevenFieldsIncludingLeadingZeroStudentId() = roundtrip("7".repeat(32), "don_de_nghi", 7)

    private fun roundtrip(document: String, kind: String, count: Int) {
        InvoiceExportHttpSession().use { http ->
            val expected = http.detail(document)
            assertNull(expected.invoice); assertTrue(expected.confirmed)
            val app = InvoiceExportApp(compose); app.open(document)
            val filename = "document-$document-r${expected.revision}.json"
            val before = http.stats(); val counts = http.stats("/__invoice219/stats")
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                app.export(); system.await(filename) { timeout, condition -> compose.waitUntil(timeout, condition) }; system.save()
                compose.waitUntil(20000) { app.state().notice == ReviewNotice.EXPORTED && !app.state().busy }
                val uri = system.created(filename); val bytes = system.read(uri); val server = http.captured(expected)
                try {
                    assertArrayEquals(server, bytes); ReviewJson.export(bytes, expected)
                    val root = JSONObject(String(bytes, Charsets.UTF_8))
                    assertEquals("1.0.0", root.getString("schema_version")); assertEquals(kind, root.getString("document_type"))
                    val data = root.getJSONObject("data"); assertEquals(count, data.length()); assertFalse(data.has("items"))
                    if (kind == "don_de_nghi") assertEquals("001225", data.getString("student_id")) else assertEquals(0L, data.getLong("total_amount"))
                    val after = http.stats()
                    for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                    assertEquals(before.getInt("events") + 1, after.getInt("events"))
                    assertEquals(counts.getInt("export_gets") + 1, http.stats("/__invoice219/stats").getInt("export_gets"))
                    app.logout()
                } finally { bytes.fill(0); server.fill(0) }
            }
        }
    }
}
