package vn.edu.docintel.android.acceptance

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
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

/** Real authenticated HTTP/SQLite/Tesseract; controlled content-provider input only. */
class ThemeWorkflowNativeTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private fun models(block: (SessionViewModel, SelectionViewModel, ReviewViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[SelectionViewModel::class.java], store[ReviewViewModel::class.java])
    }
    private fun state(): ReviewUiState { var value = ReviewUiState(); models { _, _, r -> value = r.state }; return value }
    private fun choose(label: String) {
        compose.onNodeWithTag("theme-selector").performScrollTo().performClick()
        compose.onNodeWithText(label).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Giao diện: $label").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun themeSwitchPreservesDraftOwnerNullRevisionAndDoesNotReplayWrites() {
        DedicatedEmulatorGate.requireExpectedApi()
        models { s, _, _ -> s.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { var ready = false; models { s, _, _ -> ready = s.state.verified }; ready }
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        choose("Sáng")
        compose.onNodeWithText("Đăng nhập").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(15_000) { var ready = false; models { s, _, _ -> ready = s.state.ownerId != null }; ready }
        // Settle the existing owner-revision effect before delivering controlled input.
        compose.waitForIdle()
        var owner: String? = null
        models { s, selection, _ -> owner = s.state.ownerId; selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        compose.waitUntil(15_000) { var ready = false; models { _, s, _ -> ready = s.state is SelectionState.Ready }; ready }
        var selectedHash: String? = null
        models { _, s, _ -> selectedHash = (s.state as SelectionState.Ready).value.image.sha256 }
        for (label in listOf("Sáng", "Tối")) {
            choose(label)
            models { s, selection, _ ->
                assertEquals(owner, s.state.ownerId)
                assertEquals(selectedHash, (selection.state as SelectionState.Ready).value.image.sha256)
            }
            assertNull(state().snapshot)
            compose.onNodeWithContentDescription("Xem trước ảnh tài liệu đã chọn").performScrollTo().assertIsDisplayed()
            UiAcceptanceArtifacts.capture(compose.activity, "theme187-preview-$label")
        }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
        compose.waitUntil(90_000) { state().snapshot != null && !state().busy }
        val base = state().snapshot!!
        val observations = JSONArray()
        NativeWorkflowApi(compose.activity.contentResolver).use { api ->
            val path = "/api/v1/documents/${base.target.documentId}"
            fun history(stage: String): String {
                val response = api.exchange("GET", "$path/history"); assertEquals(200, response.status)
                observations.put(JSONObject().put("stage", stage).put("history", response.json))
                return response.json.toString()
            }
            val before = history("before-theme-switch-draft")
            compose.onNodeWithTag("review-edit-seller_name").performScrollTo().performTextReplacement("Theme187 unsaved draft")
            val activity = compose.activity
            for (label in listOf("Tối", "Sáng", "Theo hệ thống")) {
                choose(label)
                assertSame(activity, compose.activity)
                assertEquals(base.target, state().snapshot!!.target)
                assertEquals(base.revision, state().snapshot!!.revision)
                assertEquals(base.machine, state().snapshot!!.machine)
                assertEquals(DocumentValue.Text("Theme187 unsaved draft"), state().draft.getValue("seller_name").value)
                models { s, _, _ -> assertEquals(owner, s.state.ownerId) }
                assertEquals(before, history("after-theme-$label"))
                compose.onNodeWithTag("review-edit-seller_name").performScrollTo().assertIsDisplayed()
                UiAcceptanceArtifacts.capture(compose.activity, "theme187-draft-$label")
            }
            compose.onNodeWithTag("review-null-seller_name").performScrollTo().performClick()
            compose.onNodeWithTag("review-dialog-accept").performClick()
            compose.onNodeWithTag("review-save").performScrollTo().performClick()
            compose.waitUntil(15_000) { state().snapshot?.revision == base.revision + 1 && !state().busy }
            assertFalse(state().canConfirm)
            assertEquals(DocumentValue.Missing, state().snapshot!!.decisions.getValue("seller_name").value)
            val saved = history("after-explicit-null-save")
            for (label in listOf("Tối", "Sáng")) {
                choose(label)
                assertFalse(state().canConfirm)
                assertEquals(base.machine, state().snapshot!!.machine)
                assertEquals(saved, history("after-saved-null-theme-$label"))
                compose.onNodeWithTag("review-confirm").performScrollTo().assertIsNotEnabled()
                UiAcceptanceArtifacts.capture(compose.activity, "theme187-null-disabled-$label")
            }
            compose.onNodeWithTag("review-edit-seller_name").performScrollTo().performTextReplacement("Theme187 persisted seller")
            compose.onNodeWithTag("review-save").performScrollTo().performClick()
            compose.waitUntil(15_000) { state().snapshot?.revision == base.revision + 2 && !state().busy }
            compose.onNodeWithTag("review-confirm").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("review-dialog-accept").performClick()
            compose.waitUntil(15_000) { state().canExport }
            val confirmed = history("after-explicit-confirm")
            val confirmedSnapshot = state().snapshot!!
            for (label in listOf("Tối", "Sáng")) {
                choose(label)
                assertTrue(state().canExport)
                assertEquals(confirmedSnapshot, state().snapshot)
                assertEquals(confirmed, history("after-confirmed-theme-$label"))
                compose.onNodeWithTag("review-export").performScrollTo().assertIsEnabled()
                UiAcceptanceArtifacts.capture(compose.activity, "theme187-export-ready-$label")
            }
            compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
            compose.waitUntil(15_000) { state().snapshot == null }
            choose("Tối"); choose("Sáng")
            models { s, _, _ -> assertNull(s.state.ownerId) }
            assertEquals(confirmed, history("after-logout-theme-switch"))
            // Actual expired HTTP session via a test-only server fixture, never a production API.
            models { s, _, _ -> s.login("alpha", "synthetic-passphrase-96".toCharArray()) }
            compose.waitUntil(15_000) { var logged = false; models { s, _, _ -> logged = s.state.ownerId != null }; logged }
            compose.waitForIdle()
            val connection = URL("http://10.0.2.2:18098/__proof/expire/alpha").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"; connection.connectTimeout = 10_000; connection.readTimeout = 10_000
                assertEquals(200, connection.responseCode)
            } finally { connection.disconnect() }
            models { s, _, _ -> s.refresh() }
            compose.waitUntil(15_000) { var expired = false; models { s, _, _ -> expired = s.state.ownerId == null && !s.state.busy }; expired }
            for (label in listOf("Tối", "Sáng")) {
                choose(label); assertNull(state().snapshot)
                compose.onNodeWithText("Đăng nhập").performScrollTo().assertExists()
                UiAcceptanceArtifacts.capture(compose.activity, "theme187-expired-$label")
            }
            api.login("alpha")
            assertEquals(confirmed, history("after-expiry-theme-switch"))
        }
        val folder = File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
        File(folder, "theme187-workflow-history.json").writeText(JSONObject().put("document", base.target.documentId)
            .put("run", base.target.runId).put("observations", observations).toString(2), Charsets.UTF_8)
    }
}
