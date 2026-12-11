package vn.edu.docintel.android.acceptance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/** Native API acceptance of persisted semantics; review/export UI remains dependency #99. */
class NativeReviewExportTest {
    @get:Rule val bounded = Timeout.seconds(120)
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private fun field(value: Any?) = JSONObject().put("is_reviewed", true).put("reviewed_value", value ?: JSONObject.NULL)
    private fun save(run: String, revision: Int, fields: JSONObject, status: String = "draft") = JSONObject()
        .put("run_id", run).put("expected_revision", revision).put("expected_status", status).put("fields", fields)
    private fun revision(run: String, revision: Int) = JSONObject().put("run_id", run).put("expected_revision", revision)

    @Test fun nativeOcrNullReloadConflictConfirmExportAndForeignOwnerIsolation() = runBlocking<Unit> {
        NativeWorkflowApi(resolver).use { api ->
            val original = api.uploadInvoice()
            val path = "/api/v1/documents/${original.documentId}"
            val first = api.exchange("GET", path)
            assertEquals(200, first.status)
            val initialRevision = first.json.getJSONObject("review").getInt("revision")
            val originalPredictions = first.json.getJSONObject("run").getJSONArray("fields").toString()
            val deletion = save(original.runId, initialRevision, JSONObject().put("total_amount", field(null)))
            val saved = api.exchange("PUT", "$path/review", deletion)
            assertEquals(200, saved.status)
            val deletedRevision = saved.json.getJSONObject("review").getInt("revision")
            val reloaded = api.exchange("GET", path).json
            val review = reloaded.getJSONObject("review")
            assertEquals(deletedRevision, review.getInt("revision"))
            val total = review.getJSONObject("fields").getJSONObject("total_amount")
            assertTrue(total.getBoolean("is_reviewed")); assertTrue(total.has("reviewed_value")); assertTrue(total.isNull("reviewed_value"))
            assertTrue(review.getJSONObject("effective_data").isNull("total_amount"))
            assertEquals(originalPredictions, reloaded.getJSONObject("run").getJSONArray("fields").toString())
            assertEquals(422, api.exchange("POST", "$path/confirm", revision(original.runId, deletedRevision)).status)
            assertEquals(409, api.exchange("PUT", "$path/review", deletion).status)
            assertEquals(deletedRevision, api.exchange("GET", path).json.getJSONObject("review").getInt("revision"))

            // Values inspected from the visible development fixture, only submitted after OCR.
            val values = JSONObject().put("invoice_number", field("0041007")).put("invoice_date", field("2026-10-08"))
                .put("seller_name", field("Công ty Giả Lập 107")).put("total_amount", field(1_000_000)).put("currency", field("VND"))
            val corrected = api.exchange("PUT", "$path/review", save(original.runId, deletedRevision, values))
            assertEquals(200, corrected.status)
            val persisted = corrected.json.getJSONObject("review").getInt("revision")
            assertEquals(0, corrected.json.getJSONObject("review").getJSONArray("validation_issues").length())
            val exportQuery = mapOf("run_id" to original.runId, "revision" to persisted.toString())
            assertEquals(409, api.exchange("GET", "$path/export", query = exportQuery).status)
            val confirmed = api.exchange("POST", "$path/confirm", revision(original.runId, persisted))
            assertEquals(200, confirmed.status)
            assertEquals("confirmed", confirmed.json.getJSONObject("review").getString("review_status"))
            val exported = api.exchange("GET", "$path/export", query = exportQuery)
            assertEquals(200, exported.status)
            assertEquals(original.documentId, exported.json.getString("document_id"))
            assertEquals(original.runId, exported.json.getString("run_id")); assertEquals(persisted, exported.json.getInt("revision"))
            assertEquals(1_000_000L, exported.json.getJSONObject("data").getLong("total_amount"))
            assertEquals("model", exported.json.getJSONObject("provenance").getString("prediction_source"))
            // An implicit draft save cannot reopen a confirmed persisted revision.
            assertEquals(409, api.exchange("PUT", "$path/review", save(original.runId, persisted, values)).status)
            val alphaLease = api.session.lease()
            api.login("beta")
            assertThrows(SessionClient.StaleSessionException::class.java) { api.session.verify(alphaLease, 200) }
            assertEquals(404, api.exchange("GET", path).status)
            assertEquals(404, api.exchange("PUT", "$path/review", save(original.runId, persisted, values)).status)
            assertEquals(404, api.exchange("GET", "$path/export", query = exportQuery).status)
            api.login("alpha")
            assertEquals(exported.json.getJSONObject("data").toString(), api.exchange("GET", "$path/export", query = exportQuery).json.getJSONObject("data").toString())
        }
    }
}
