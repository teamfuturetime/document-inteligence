package vn.edu.docintel.android.acceptance

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.accessibilityservice.AccessibilityServiceInfo
import android.net.Uri
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Automated visual evidence at the current font scale. Controlled input; real OCR and DocumentsUI. */
class PostIntegrationUiSmokeTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun models(block: (SessionViewModel, SelectionViewModel, ReviewViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[SelectionViewModel::class.java], store[ReviewViewModel::class.java])
    }
    private fun state(): ReviewUiState { var result = ReviewUiState(); models { _, _, review -> result = review.state }; return result }
    private fun capture(label: String) {
        compose.waitForIdle()
        val snapshot = state().snapshot!!
        UiAcceptanceArtifacts.capture(compose.activity, "smoke-$label", JSONObject()
            .put("document_id", snapshot.target.documentId).put("run_id", snapshot.target.runId)
            .put("revision", snapshot.revision).put("confirmed", snapshot.confirmed)
            .put("access_verified", state().accessVerified).put("mode", "automated_smoke_not_human_QA"))
    }

    @Test fun portraitLandscapeReviewAndActualChooserRemainReachable() {
        val previous = compose.activity.requestedOrientation
        val automation = instrumentation.uiAutomation
        val previousFlags = automation.serviceInfo.flags
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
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
            val initial = state().snapshot!!
            NativeWorkflowApi(compose.activity.contentResolver).use { api ->
                fun history() = api.exchange("GET", "/api/v1/documents/${initial.target.documentId}/history")
                    .also { assertEquals(200, it.status) }.json.toString()
                val before = history()
                compose.onNodeWithContentDescription(compose.activity.getString(R.string.image_preview_description)).performScrollTo().assertIsDisplayed()
                capture("preview-portrait")
                compose.onNodeWithTag("review-edit-seller_name").performScrollTo().assertIsDisplayed()
                capture("review-portrait")
                compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && state().accessVerified && !state().busy }
                compose.onNodeWithTag("review-edit-seller_name").performScrollTo().assertIsDisplayed()
                capture("review-landscape")
                compose.onNodeWithTag("review-null-seller_name").performScrollTo().assertIsDisplayed()
                capture("delete-control-landscape")
                assertEquals(initial, state().snapshot)
                assertEquals("Rotation/read-only refresh must not save/export", before, history())
                compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT && state().accessVerified && !state().busy }
                compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("0")
                compose.onNodeWithTag("review-save").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().snapshot?.revision == 2L && !state().busy }
                compose.onNodeWithTag("review-confirm").performScrollTo().performClick()
                compose.onNodeWithTag("review-dialog-accept").performClick()
                compose.waitUntil(15_000) { state().canExport && !state().busy }
                compose.onNodeWithTag("review-export").performScrollTo().assertIsDisplayed()
                capture("confirmed-export-control")
                val confirmed = state().snapshot!!
                val beforeChooser = history()
                compose.onNodeWithTag("review-export").performClick()
                compose.waitUntil(15_000) { instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() == "com.android.documentsui" }
                capture("actual-documentsui")
                fun back() {
                    automation.executeShellCommand("input keyevent BACK").use { descriptor ->
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                }
                fun resumed(): Boolean {
                    var result = false
                    instrumentation.runOnMainSync {
                        result = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).any { it is MainActivity }
                    }
                    return result
                }
                fun imeVisible() = automation.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                // First dismiss IME if present. Wait for its actual window disappearance before
                // sending the one chooser-cancel Back; a stale root must not replay Back into app.
                if (imeVisible()) { back(); compose.waitUntil(10_000) { !imeVisible() || resumed() } }
                if (!resumed()) { back(); compose.waitUntil(10_000) { resumed() } }
                compose.waitUntil(15_000) { state().accessVerified && !state().busy }
                assertEquals(confirmed, state().snapshot)
                assertEquals(beforeChooser, history())
                assertNull(state().exported)
                compose.onNodeWithTag("review-export").performScrollTo().assertIsDisplayed()
                capture("verified-after-chooser-cancel")
                // Keep the exact saved server bytes/receipt as evidence, not a second export response.
                val filename = "document-${confirmed.target.documentId}-r${confirmed.revision}.json"
                fun descendants(n: android.view.accessibility.AccessibilityNodeInfo): Sequence<android.view.accessibility.AccessibilityNodeInfo> = sequence {
                    yield(n)
                    for (i in 0 until n.childCount) n.getChild(i)?.let { yieldAll(descendants(it)) }
                }
                compose.onNodeWithTag("review-export").performClick()
                compose.waitUntil(15_000) {
                    val root = automation.rootInActiveWindow
                    root?.packageName?.toString() == "com.android.documentsui" && descendants(root).any { it.text?.toString() == filename }
                }
                capture("actual-documentsui-save")
                var clickedSave = false
                compose.waitUntil(15_000) {
                    if (!clickedSave) {
                        val root = automation.rootInActiveWindow
                        val button = root?.let { descendants(it).firstOrNull { n -> n.isEnabled && n.isClickable &&
                            (n.viewIdResourceName == "com.android.documentsui:id/action_menu_select" || n.text?.toString()?.lowercase() in listOf("save", "lưu")) } }
                        clickedSave = button?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                    clickedSave
                }
                compose.waitUntil(20_000) { state().exported != null && !state().busy }
                val receipt = state().exported!!
                fun readSaved() = automation.executeShellCommand("cat /sdcard/Download/$filename").use { descriptor ->
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                }
                val bytes = readSaved()
                assertEquals(receipt.sizeBytes, bytes.size)
                val sha = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                assertEquals(receipt.sha256, sha)
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                assertEquals(confirmed.target.documentId, json.getString("document_id"))
                assertEquals(confirmed.target.runId, json.getString("run_id"))
                assertEquals(confirmed.revision, json.getLong("revision"))
                assertEquals("confirmed", json.getString("review_status"))
                val zero = json.getJSONObject("data").get("total_amount")
                assertTrue(zero is Int || zero is Long)
                assertEquals(0L, (zero as Number).toLong())
                val output = java.io.File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
                java.io.File(output, "smoke-exported-server.json").writeBytes(bytes)
                val savedReceipt = JSONObject().put("sha256", sha).put("size_bytes", bytes.size)
                    .put("document_id", confirmed.target.documentId).put("run_id", confirmed.target.runId)
                    .put("revision", confirmed.revision).put("review_status", "confirmed").put("integer_zero", true)
                compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().snapshot == null }
                assertArrayEquals("User-saved file must survive logout", bytes, readSaved())
                savedReceipt.put("logout_file_retained", true)
                java.io.File(output, "smoke-export-receipt.json").writeText(savedReceipt.toString(2), Charsets.UTF_8)
                automation.executeShellCommand("rm /sdcard/Download/$filename").use { descriptor ->
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                }

            }
        } catch (error: Throwable) { primary = error; throw error
        } finally {
            try {
                automation.serviceInfo = automation.serviceInfo.apply { flags = previousFlags }
                compose.runOnUiThread { compose.activity.requestedOrientation = previous }
            } catch (cleanup: Throwable) {
                if (primary != null) primary.addSuppressed(cleanup) else throw cleanup
            }
        }
    }
}
