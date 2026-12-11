package vn.edu.docintel.android.acceptance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/** Real native OCR/API supplement to UI null/zero tests: raw saved decisions are not effective values. */
class PostIntegrationReviewValuesTest {
    @get:Rule val bounded = Timeout.seconds(120)

    @Test fun persistedNullEmptyUnreviewedOmissionAndIntegerZeroStayDistinct() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val observations = JSONArray()
        NativeWorkflowApi(app.contentResolver).use { api ->
            val document = api.uploadInvoice()
            val path = "/api/v1/documents/${document.documentId}"
            fun read(): JSONObject = api.exchange("GET", path).also { assertEquals(200, it.status) }.json
            val initial = read()
            assertEquals("model", initial.getJSONObject("run").getJSONObject("metadata").getString("prediction_source"))
            val machine = initial.getJSONObject("run").getJSONArray("fields").toString()
            fun save(fields: JSONObject): JSONObject {
                val current = read().getJSONObject("review")
                val body = JSONObject().put("run_id", document.runId).put("expected_revision", current.getInt("revision"))
                    .put("expected_status", "draft").put("fields", fields)
                val result = api.exchange("PUT", "$path/review", body)
                assertEquals(200, result.status)
                val loaded = read()
                assertEquals(result.json.getJSONObject("review").getInt("revision"), loaded.getJSONObject("review").getInt("revision"))
                assertEquals(machine, loaded.getJSONObject("run").getJSONArray("fields").toString())
                observations.put(JSONObject().put("review", loaded.getJSONObject("review")).put("machine_unchanged", true))
                return loaded.getJSONObject("review")
            }
            fun decision(reviewed: Boolean, value: Any?) = JSONObject().put("is_reviewed", reviewed).put("reviewed_value", value ?: JSONObject.NULL)
            val deleted = save(JSONObject().put("seller_name", decision(true, null)))
            assertTrue(deleted.getJSONObject("fields").getJSONObject("seller_name").isNull("reviewed_value"))
            assertTrue(deleted.getJSONObject("effective_data").isNull("seller_name"))
            val empty = save(JSONObject().put("seller_name", decision(true, "")))
            val savedEmpty = empty.getJSONObject("fields").getJSONObject("seller_name")
            assertTrue(savedEmpty.getBoolean("is_reviewed"))
            assertFalse(savedEmpty.isNull("reviewed_value"))
            assertEquals("", savedEmpty.getString("reviewed_value"))
            // Effective normalized data can abstain for empty text while the saved decision stays empty.
            val omitted = save(JSONObject().put("total_amount", decision(true, 0)))
            assertEquals(savedEmpty.toString(), omitted.getJSONObject("fields").getJSONObject("seller_name").toString())
            val amount = omitted.getJSONObject("effective_data").get("total_amount")
            assertTrue(amount is Int || amount is Long)
            assertEquals(0L, (amount as Number).toLong())
            val restored = save(JSONObject().put("seller_name", decision(false, null)))
            val unreviewed = restored.getJSONObject("fields").getJSONObject("seller_name")
            assertFalse(unreviewed.getBoolean("is_reviewed"))
            assertTrue(unreviewed.isNull("reviewed_value"))
            val seller = initial.getJSONObject("run").getJSONArray("fields").let { fields ->
                (0 until fields.length()).map(fields::getJSONObject).single { it.getString("field_id") == "seller_name" }
            }
            assertEquals(seller.get("normalized_value"), restored.getJSONObject("effective_data").get("seller_name"))
            val dir = File(app.cacheDir, "issue122").apply { mkdirs() }
            File(dir, "persisted-value-distinctions.json").writeText(JSONObject()
                .put("document_id", document.documentId).put("run_id", document.runId)
                .put("observations", observations).put("inference_source", "model")
                .put("mode", "native_API_supplement_not_system_UI").toString(2), Charsets.UTF_8)
        }
    }
}
