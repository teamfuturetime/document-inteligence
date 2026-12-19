package vn.edu.docintel.android.acceptance

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.graphics.Bitmap
import java.io.File
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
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

/** Actual Android UI, session/TCP/SQLite/Tesseract. The selected image uses the test provider. */
class NativeReviewProgressTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)

    private fun models(block: (SessionViewModel, SelectionViewModel, ReviewViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[SelectionViewModel::class.java], store[ReviewViewModel::class.java])
    }

    private fun state(): ReviewUiState {
        var result = ReviewUiState()
        models { _, _, review -> result = review.state }
        return result
    }

    private fun imeVisible(): Boolean = compose.runOnUiThread {
        ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    }

    @Test fun invoiceHasFiveFieldsAndNavigationDoesNotWrite() = walkthrough("invoice", "hoa_don", 5)
    @Test fun applicationHasSevenFieldsAndNavigationDoesNotWrite() = walkthrough("application", "don_de_nghi", 7)

    private fun assertNavigationReached(field: String) {
        val tag = "review-edit-$field"
        val editor = compose.onNodeWithTag(tag)
        // The app owns the animated scroll. Wait for it without scrolling from the test.
        compose.waitUntil(15_000) {
            val node = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().singleOrNull()
            node?.config?.getOrElse(SemanticsProperties.Focused) { false } == true && editor.isDisplayed()
        }
        editor.assertIsFocused().assertIsDisplayed()
    }

    private fun verifyThemeSwitchPreservesDraft(
        draft: Map<String, vn.edu.docintel.android.review.ReviewDecision>,
        count: Int,
    ) {
        val theme = compose.onNodeWithTag("theme-selector")
        val initial = theme.fetchSemanticsNode().config[SemanticsProperties.Text].single().text.substringAfter(": ")
        val alternate = if (initial == "Tối") "Sáng" else "Tối"
        fun select(value: String) {
            theme.performScrollTo().performClick()
            compose.onNodeWithText(value).performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Giao diện: $value").fetchSemanticsNodes().isNotEmpty() }
        }
        try {
            select(alternate)
            compose.onNodeWithTag("review-progress-count").performScrollTo()
                .assertTextEquals("Đã đối chiếu 1/$count trường")
            assertEquals(draft, state().draft)
        } finally {
            select(initial)
        }
    }

    private fun walkthrough(fixture: String, type: String, count: Int) {
        DedicatedEmulatorGate.requireExpectedApi()
        val args = InstrumentationRegistry.getArguments()
        val scale = args.getString("expected_font_scale")?.toFloat() ?: 1f
        val previous = compose.activity.requestedOrientation
        fun orient(value: Int, configuration: Int) {
            compose.runOnUiThread { compose.activity.requestedOrientation = value }
            compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == configuration }
        }
        try {
            orient(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
            assertEquals(scale, compose.activity.resources.configuration.fontScale, 0.001f)
            models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
            compose.waitUntil(15_000) {
                var ready = false
                models { session, _, _ -> ready = session.state.verified }
                ready
            }
            compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
            compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
            compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
            compose.waitUntil(15_000) {
                var signedIn = false
                models { session, _, _ -> signedIn = session.state.ownerId != null }
                signedIn
            }
            compose.waitForIdle()
            val typeLabel = compose.activity.getString(if (type == "hoa_don") R.string.document_invoice else R.string.document_application)
            compose.onNodeWithText(typeLabel, substring = false).performScrollTo().performClick()
            models { _, selection, _ -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/$fixture")) }
            compose.waitUntil(15_000) {
                var selected = false
                models { _, selection, _ -> selected = selection.state is SelectionState.Ready }
                selected
            }
            compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
            compose.waitUntil(90_000) { state().snapshot != null && !state().busy }
            val original = state().snapshot!!
            assertEquals(type, original.target.documentType)
            val ids = original.definitions.map { it.id }
            assertEquals(count, ids.size)
            val first = ids[0]
            val second = ids[1]
            NativeWorkflowApi(compose.activity.contentResolver).use { api ->
                fun history() = api.exchange("GET", "/api/v1/documents/${original.target.documentId}/history")
                    .also { assertEquals(200, it.status) }.json.toString()
                val before = history()
                fun capture(stage: String) {
                    UiAcceptanceArtifacts.capture(compose.activity, "issue190-$fixture-$stage", JSONObject()
                        .put("revision", state().snapshot!!.revision).put("run_id", original.target.runId)
                        .put("fields", count).put("ime_visible", imeVisible()).put("font_scale", scale.toDouble()))
                }
                compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 0/$count trường")
                capture("portrait-progress")
                compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
                assertNavigationReached(first)
                assertEquals(original, state().snapshot)
                assertTrue(state().draft.isEmpty())
                compose.onNodeWithTag("review-edit-$first").performClick()
                compose.waitUntil(15_000) { imeVisible() }
                compose.onNodeWithTag("review-edit-$first").performTextReplacement("190 draft")
                val draft = state().draft
                capture("portrait-ime")
                verifyThemeSwitchPreservesDraft(draft, count)
                compose.onNodeWithTag("review-edit-$first").performScrollTo().performClick()
                compose.waitUntil(15_000) { imeVisible() }
                compose.onNodeWithTag("review-next-$first").performScrollTo().performClick()
                assertNavigationReached(second)
                assertEquals(draft, state().draft)
                assertEquals(original.revision, state().snapshot!!.revision)
                orient(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
                compose.awaitReviewNode("review-progress-count", Configuration.ORIENTATION_LANDSCAPE, "issue190-$fixture-landscape")
                assertEquals(draft, state().draft)
                compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 1/$count trường")
                capture("landscape-progress")
                compose.onNodeWithTag("review-previous-$second").performScrollTo().performClick()
                assertNavigationReached(first)
                compose.onNodeWithTag("review-next-$first").performScrollTo().performClick()
                assertNavigationReached(second)
                assertEquals(draft, state().draft)
                compose.onNodeWithTag("review-edit-$second").performScrollTo().performClick()
                compose.waitUntil(15_000) { imeVisible() }
                compose.onNodeWithTag("review-edit-$second").assertIsFocused().assertIsDisplayed()
                capture("landscape-ime")
                val screen = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                try {
                    val directory = File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
                    File(directory, "issue190-$fixture-landscape-ime-system.png").outputStream().use {
                        assertTrue(screen.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally { screen.recycle() }
                compose.onNodeWithTag("review-save").performScrollTo().assertIsDisplayed().assertIsEnabled()
                assertTrue("Save is reachable while IME remains visible", imeVisible())
                capture("landscape-save-ime")
                compose.activityRule.scenario.recreate()
                compose.awaitReviewNode("review-progress-count", Configuration.ORIENTATION_LANDSCAPE, "issue190-$fixture-recreated")
                assertEquals(draft, state().draft)
                compose.onNodeWithTag("review-progress-count").performScrollTo()
                    .assertTextEquals("Đã đối chiếu 1/$count trường")
                capture("recreated-progress")
                assertEquals(original, state().snapshot)
                assertEquals(before, history())
                compose.onNodeWithTag("review-save").performScrollTo().performClick()
                compose.waitUntil(15_000) { state().snapshot?.revision == original.revision + 1 && !state().busy }
                assertTrue(state().draft.isEmpty())
                compose.onNodeWithTag("review-reload").performScrollTo().performClick()
                compose.waitUntil(15_000) { !state().busy }
                compose.onNodeWithTag("review-progress-count").performScrollTo()
                    .assertTextEquals("Đã đối chiếu 1/$count trường")
                assertEquals(original.revision + 1, state().snapshot!!.revision)
                assertEquals(draft.getValue(first), state().snapshot!!.decisions.getValue(first))
                assertNotEquals("Only explicit Save changes backend history", before, history())
                capture("persisted-progress")
            }
            compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
            compose.waitUntil(15_000) { state().snapshot == null }
            compose.onNodeWithTag("review-check-first").assertDoesNotExist()
        } finally {
            compose.runOnUiThread { compose.activity.requestedOrientation = previous }
        }
    }
}
