package vn.edu.docintel.android.acceptance

import android.net.Uri
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.review.ReviewNotice
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.DocumentValue

/** Automated real DocumentsUI acceptance on a disposable AVD, not a human/manual QA claim. */
class NativeDocumentsUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private var previousWindowFlags: Int? = null
    @Before fun retrieveSystemWindows() {
        previousWindowFlags = automation.serviceInfo.flags
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS }
    }
    @After fun restoreSystemWindowFlags() {
        previousWindowFlags?.let { previous -> automation.serviceInfo = automation.serviceInfo.apply { flags = previous } }
    }

    private fun models(block: (SessionViewModel, ReviewViewModel, SelectionViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[ReviewViewModel::class.java], store[SelectionViewModel::class.java])
    }
    private fun state(): ReviewUiState { var result = ReviewUiState(); models { _, review, _ -> result = review.state }; return result }

    @Test fun cancelThenSaveThroughSystemDocumentsUiPreservesConfirmedRevisionAndBytes() {
        check(Build.HARDWARE.contains("ranchu")) { "Requires the dedicated synthetic emulator" }
        models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.ownerId != null }; ready }
        compose.waitForIdle()
        models { _, _, selection -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        compose.waitUntil(15_000) { var ready = false; models { _, _, selection -> ready = selection.state is SelectionState.Ready }; ready }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
        compose.waitUntil(90_000) { state().snapshot != null && !state().busy }
        val machine = state().snapshot!!.machine
        compose.onNodeWithTag("review-null-seller_name").performScrollTo().performClick()
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().snapshot?.revision == 2L && !state().busy }
        compose.onNodeWithTag("review-reload").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().notice == ReviewNotice.LOADED && !state().busy }
        assertTrue(state().snapshot!!.decisions.getValue("seller_name").isReviewed)
        assertEquals(DocumentValue.Missing, state().snapshot!!.effective["seller_name"])
        assertEquals(machine, state().snapshot!!.machine)
        compose.onNodeWithTag("review-confirm").performScrollTo().assertIsNotEnabled()
        // Restore an explicit review from the machine text only after OCR; no gold input.
        val seller = (machine.getValue("seller_name") as DocumentValue.Text).text
        compose.onNodeWithTag("review-edit-seller_name").performScrollTo().performTextReplacement(seller)
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("0")
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().snapshot?.revision == 3L && !state().busy }
        compose.onNodeWithTag("review-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.waitUntil(15_000) { state().snapshot?.confirmed == true && !state().busy }
        val confirmed = state().snapshot!!
        val filename = "document-${confirmed.target.documentId}-r${confirmed.revision}.json"

        NativeWorkflowApi(compose.activity.contentResolver).use { api ->
            fun history() = api.exchange("GET", "/api/v1/documents/${confirmed.target.documentId}/history").also { assertEquals(200, it.status) }.json.toString()
            val beforeCancel = history()
            compose.onNodeWithTag("review-export").performScrollTo().performClick()
            awaitChooser(filename)
            // Back delivers a genuine cancelled ActivityResult; do not invoke exportTo directly.
            repeat(3) {
                if (automation.rootInActiveWindow?.packageName?.toString() != "vn.edu.docintel.android") {
                    // First Back can dismiss the filename keyboard on this system image.
                    shell("input keyevent BACK")
                    SystemClock.sleep(500)
                }
            }
            try {
                compose.waitUntil(15_000) { state().accessVerified && !state().busy }
            } catch (failure: Throwable) {
                var details = ""
                models { session, review, selection ->
                    val upload = ViewModelProvider(compose.activity)[vn.edu.docintel.android.upload.UploadViewModel::class.java]
                    details = "verified=${session.state.verified},owner=${session.state.ownerId != null},ownerRevision=${session.ownerRevision}," +
                        "selection=${selection.state.javaClass.simpleName},selectionRevision=${selection.selectionRevision},upload=${upload.state.phase}," +
                        "snapshot=${review.state.snapshot != null},access=${review.state.accessVerified},busy=${review.state.busy}"
                }
                throw AssertionError("After cancel: $details; active=${automation.rootInActiveWindow?.packageName}", failure)
            }
            assertNull(state().exported)
            assertEquals(confirmed, state().snapshot)
            assertEquals("Chooser cancellation must not export/save/confirm", beforeCancel, history())

            compose.onNodeWithTag("review-export").performScrollTo().performClick()
            awaitChooser(filename)
            val saveDeadline = SystemClock.uptimeMillis() + 15_000
            var saved = false
            while (!saved && SystemClock.uptimeMillis() < saveDeadline) {
                val root = DocumentsUiWindow.root(automation)
                if (root?.packageName?.toString() == "com.android.documentsui") {
                    val save = descendants(root).firstOrNull {
                        it.isEnabled && it.isClickable && (it.viewIdResourceName == "com.android.documentsui:id/action_menu_select" ||
                            it.text?.toString()?.lowercase() in listOf("save", "lưu"))
                    }
                    saved = save?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                }
                if (!saved) SystemClock.sleep(100)
            }
            assertTrue("DocumentsUI Save action missing", saved)
            try {
                compose.waitUntil(20_000) { state().exported != null && !state().busy }
            } catch (failure: Throwable) {
                var details = ""
                models { session, review, _ ->
                    details = "verified=${session.state.verified},owner=${session.state.ownerId != null},sessionBusy=${session.state.busy}," +
                        "reviewActivity=${review.state.activity},access=${review.state.accessVerified},issue=${review.state.issue}," +
                        "comparison=${review.state.needsComparison},lifecycle=${compose.activity.lifecycle.currentState}"
                }
                throw AssertionError("After Save: $details; active=${automation.rootInActiveWindow?.packageName}", failure)
            }
            val receipt = state().exported!!
            val bytes = shell("cat /sdcard/Download/$filename")
            assertEquals(receipt.sizeBytes, bytes.size)
            assertEquals(receipt.sha256, MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            assertEquals(confirmed.target.documentId, json.getString("document_id"))
            assertEquals(confirmed.target.runId, json.getString("run_id"))
            assertEquals(confirmed.revision, json.getLong("revision"))
            assertEquals(0L, json.getJSONObject("data").getLong("total_amount"))
            assertEquals(confirmed, state().snapshot)
            val artifacts = File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
            File(artifacts, "issue176-system-saved.json").writeBytes(bytes)
            File(artifacts, "issue176-system-export-observations.json").writeText(
                JSONObject().put("document_id", confirmed.target.documentId).put("run_id", confirmed.target.runId)
                    .put("revision", confirmed.revision).put("bytes", bytes.size).put("sha256", receipt.sha256)
                    .put("before_cancel", JSONObject(beforeCancel)).put("after_save", JSONObject(history())).toString(2),
                Charsets.UTF_8,
            )
            UiAcceptanceArtifacts.capture(compose.activity, "issue176-system-export-saved", JSONObject()
                .put("document_id", confirmed.target.documentId).put("run_id", confirmed.target.runId)
                .put("revision", confirmed.revision).put("sha256", receipt.sha256))
            // The destination is a user-owned copy: logout must not delete it.
            compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
            compose.waitUntil(15_000) { state().snapshot == null }
            assertArrayEquals(bytes, shell("cat /sdcard/Download/$filename"))
            shell("rm /sdcard/Download/$filename")
        }
    }

    private fun awaitChooser(filename: String): AccessibilityNodeInfo {
        // CreateDocument now launches from LaunchedEffect. Drive Compose frames
        // while observing the real system window; a raw sleep loop freezes launch.
        var destination: AccessibilityNodeInfo? = null
        try {
            compose.waitUntil(15_000) {
                destination = DocumentsUiWindow.destination(automation, filename)
                destination != null
            }
        } catch (failure: ComposeTimeoutException) {
            throw IllegalStateException("DocumentsUI filename/writable-root gate not satisfied: expected=$filename, active=${automation.rootInActiveWindow?.packageName}", failure)
        }
        return checkNotNull(destination)
    }
    private fun descendants(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(descendants(it)) }
    }
    private fun shell(command: String): ByteArray = automation.executeShellCommand(command).use { descriptor ->
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }
}
