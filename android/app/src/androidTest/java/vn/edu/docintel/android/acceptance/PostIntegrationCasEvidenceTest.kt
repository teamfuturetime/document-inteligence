package vn.edu.docintel.android.acceptance

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.DocumentValue

/** Supplement existing CAS workflow with persisted history/no-write observations and comparison captures. */
class PostIntegrationCasEvidenceTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private fun models(block: (SessionViewModel, SelectionViewModel, ReviewViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[SelectionViewModel::class.java], store[ReviewViewModel::class.java])
    }
    private fun state(): ReviewUiState { var r = ReviewUiState(); models { _, _, review -> r = review.state }; return r }

    @Test fun realConflictAndKeepLocalDoNotWriteUntilExplicitSave() {
        val previous = compose.activity.requestedOrientation
        var primary: Throwable? = null
        try {
            models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
            compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
            compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
            compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
            compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
            compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.ownerId != null }; ready }
            compose.waitForIdle()
            models { _, selection, _ -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
            compose.waitUntil(15_000) { var ready = false; models { _, selection, _ -> ready = selection.state is SelectionState.Ready }; ready }
            compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
            compose.waitUntil(90_000) { state().snapshot != null && !state().busy }
            val base = state().snapshot!!
            NativeWorkflowApi(compose.activity.contentResolver).use { api ->
                val path = "/api/v1/documents/${base.target.documentId}"
                val observations = JSONArray()
                fun history(label: String): String {
                    val h = api.exchange("GET", "$path/history").also { assertEquals(200, it.status) }.json.toString()
                    observations.put(JSONObject().put("stage", label).put("history", JSONObject(h)))
                    return h
                }
                val before = history("before-draft")
                compose.onNodeWithTag("review-edit-seller_name").performScrollTo().performTextReplacement("Local draft 122")
                compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && state().accessVerified && !state().busy }
                compose.activityRule.scenario.recreate()
                compose.waitUntil(15_000) { state().accessVerified && !state().busy }
                assertEquals(DocumentValue.Text("Local draft 122"), state().draft.getValue("seller_name").value)
                assertEquals(base.revision, state().snapshot!!.revision)
                assertEquals(before, history("after-rotation-recreate"))
                val body = JSONObject().put("run_id", base.target.runId).put("expected_revision", base.revision).put("expected_status", "draft")
                    .put("fields", JSONObject().put("seller_name", JSONObject().put("is_reviewed", true).put("reviewed_value", "Remote editor 122")))
                val remote = api.exchange("PUT", "$path/review", body)
                assertEquals(200, remote.status)
                assertEquals(base.revision + 1, remote.json.getJSONObject("review").getLong("revision"))
                val remoteHistory = history("after-remote-save")
                compose.onNodeWithTag("review-save").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().comparison != null && !state().busy }
                assertEquals(DocumentValue.Text("Local draft 122"), state().draft.getValue("seller_name").value)
                assertEquals(remoteHistory, history("after-stale-save-409"))
                compose.onNodeWithTag("review-keep-local").performScrollTo().assertIsDisplayed()
                compose.waitForIdle()
                UiAcceptanceArtifacts.capture(compose.activity, "cas-manual-comparison", JSONObject().put("document_id", base.target.documentId))
                compose.onNodeWithTag("review-keep-local").performClick()
                assertEquals(base.revision + 1, state().snapshot!!.revision)
                assertEquals(DocumentValue.Text("Local draft 122"), state().draft.getValue("seller_name").value)
                models { session, _, _ -> session.refresh() }
                compose.waitUntil(15_000) { state().accessVerified && !state().busy }
                compose.waitForIdle()
                assertEquals(remoteHistory, history("after-keep-local-and-read-only-refresh"))
                compose.onNodeWithTag("review-save").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().snapshot?.revision == base.revision + 2 && !state().busy }
                val loaded = api.exchange("GET", path).also { assertEquals(200, it.status) }.json
                assertEquals(base.revision + 2, loaded.getJSONObject("review").getLong("revision"))
                assertEquals("Local draft 122", loaded.getJSONObject("review").getJSONObject("effective_data").getString("seller_name"))
                assertEquals(base.machine, state().snapshot!!.machine)
                history("after-explicit-save")
                val output = File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
                File(output, "cas-history-observations.json").writeText(JSONObject().put("document_id", base.target.documentId)
                    .put("run_id", base.target.runId).put("observations", observations).toString(2), Charsets.UTF_8)
                compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().snapshot == null }
            }
        } catch (error: Throwable) { primary = error; throw error
        } finally {
            try { compose.runOnUiThread { compose.activity.requestedOrientation = previous } }
            catch (cleanup: Throwable) { if (primary != null) primary.addSuppressed(cleanup) else throw cleanup }
        }
    }
}
