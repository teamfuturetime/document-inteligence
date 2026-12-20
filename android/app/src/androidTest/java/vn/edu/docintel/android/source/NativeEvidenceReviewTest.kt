package vn.edu.docintel.android.source

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.LibraryPhase
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Android UI and TCP against the loopback SQLite fixture with seeded evidence, no OCR. */
class NativeEvidenceReviewTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val base = InstrumentationRegistry.getArguments().getString("evidenceProofBase")
        ?: "http://10.0.2.2:18436"

    private inline fun <reified T : androidx.lifecycle.ViewModel> model(): T =
        ViewModelProvider(compose.activity)[T::class.java]

    private fun endpoint(path: String, method: String = "GET"): String {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = method
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }

    private fun open() {
        compose.runOnIdle { model<SessionViewModel>().configure(ConnectionSettings(base, "http://localhost:5173")) }
        compose.waitUntil(20_000) { compose.runOnUiThread { model<SessionViewModel>().state.verified } }
        compose.runOnIdle { model<SessionViewModel>().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { compose.runOnUiThread { model<LibraryViewModel>().state.phase == LibraryPhase.READY } }
        compose.onNodeWithText("Trang sau").performScrollTo().performClick()
        compose.waitUntil(20_000) { compose.runOnUiThread { model<LibraryViewModel>().state.let { it.phase == LibraryPhase.READY && it.request.offset == 10 } } }
        compose.onNodeWithTag("library-open-${"a".repeat(32)}").performScrollTo().performClick()
        compose.waitUntil(20_000) { compose.runOnUiThread { model<ReviewViewModel>().state.let { it.snapshot?.revision == 3L && !it.busy } } }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Ảnh nguồn từ máy chủ").fetchSemanticsNodes().size == 1
        }
    }

    @Test fun authenticatedOverlayFocusesFormAndRetainsSelectionAcrossRotationWithoutWrites() {
        val before = endpoint("/__library/stats")
        open()
        val canvas = compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ")
        canvas.performScrollTo().performTouchInput {
            val transform = SourceTransform(SourceFrame(120, 80), width.toFloat(), height.toFloat(), SourceViewport())
            click(Offset(transform.viewportX(59f), transform.viewportY(40f)))
        }
        compose.onNodeWithTag("review-edit-invoice_number").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("review-edit-currency").performScrollTo().performClick().assertIsFocused()
        compose.onNodeWithTag("evidence-status").performScrollTo().assertTextContains("không có vùng bằng chứng.", substring = true)
        compose.runOnIdle { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(20_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("evidence-status").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithTag("evidence-status").performScrollTo().assertTextContains("không có vùng bằng chứng.", substring = true)
        compose.onNodeWithTag("evidence-field-menu").performScrollTo().performClick()
        compose.onNodeWithTag("evidence-choose-seller_name").performClick()
        canvas.performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.cacheDir.resolve("issue189-overlay.png").outputStream().use {
                    view.draw(Canvas(image))
                    val pixels = IntArray(image.width)
                    val paintedSelection = (0 until image.height).any { y ->
                        image.getPixels(pixels, 0, image.width, 0, y, image.width, 1)
                        pixels.contains(Color.YELLOW)
                    }
                    assertTrue("The rendered frame must contain the selected evidence stroke", paintedSelection)
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { image.recycle() }
            val state = model<ReviewViewModel>().state
            assertTrue(state.draft.isEmpty())
            assertEquals(3L, state.snapshot!!.revision)
            assertTrue(state.snapshot!!.confirmed)
        }
        assertEquals(before, endpoint("/__library/stats"))
    }

    @Test fun pauseHidesEvidenceAndResumeRetainsSelectionWithoutWrites() {
        val before = endpoint("/__library/stats")
        open()
        compose.onNodeWithTag("review-edit-currency").performScrollTo().performClick()
        val expected = compose.onNodeWithTag("evidence-status").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text }
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.onNodeWithTag("evidence-status").assertDoesNotExist()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("evidence-status").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithTag("evidence-status").performScrollTo().assertTextEquals(expected)
        assertEquals(before, endpoint("/__library/stats"))
    }

    @Test fun expiredSessionHidesViewerAndReviewContext() {
        open()
        compose.onNodeWithTag("evidence-field-menu").performScrollTo().performClick()
        compose.onNodeWithTag("evidence-choose-seller_name").performClick()
        compose.onNodeWithTag("review-edit-seller_name").assertIsFocused()
        endpoint("/__proof/revoke/alpha", "POST")
        compose.runOnIdle { model<SessionViewModel>().refresh() }
        compose.waitUntil(20_000) { compose.runOnUiThread { model<SessionViewModel>().state.ownerId == null } }
        compose.onNodeWithTag("evidence-status").assertDoesNotExist()
        compose.onNodeWithTag("review-edit-seller_name").assertDoesNotExist()
    }
}
