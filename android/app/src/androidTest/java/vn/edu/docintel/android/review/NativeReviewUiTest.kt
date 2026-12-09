package vn.edu.docintel.android.review

import android.net.Uri
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.DocumentValue

/** Native backend + real app UI; chosen output is a controlled ContentProvider, not a fake HTTP client. */
class NativeReviewUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private fun models(block: (SessionViewModel, ReviewViewModel, SelectionViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[ReviewViewModel::class.java], store[SelectionViewModel::class.java])
    }
    private fun state(): ReviewUiState { var result = ReviewUiState(); models { _, review, _ -> result = review.state }; return result }
    private fun waitRevision(revision: Long) = compose.waitUntil(15_000) { state().snapshot?.revision == revision && !state().busy }
    @Test fun nativeEditRotationManualConflictConfirmExportAndLogout() {
        models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.ownerId != null }; ready }
        // Settle owner-binding effects before injecting a URI directly into the ViewModel.
        compose.waitForIdle()
        models { _, _, selection -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        compose.waitUntil(15_000) { var ready = false; models { _, _, selection -> ready = selection.state is SelectionState.Ready }; ready }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
        compose.waitUntil(90_000) { state().snapshot != null }
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("0")
        compose.onNodeWithTag("review-save").performScrollTo().performClick(); waitRevision(2)
        assertEquals(DocumentValue.Integer(0), state().snapshot!!.effective["total_amount"])
        compose.onNodeWithTag("review-edit-seller_name").performScrollTo().performTextReplacement("Local draft 99")
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && state().accessVerified && !state().busy }
        assertEquals(DocumentValue.Text("Local draft 99"), state().draft.getValue("seller_name").value)
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT && state().accessVerified && !state().busy }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15_000) { state().accessVerified && !state().busy }
        compose.onNodeWithTag("review-edit-seller_name").performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Local draft 99")))
        assertEquals(2L, state().snapshot!!.revision)
        var gateway: AndroidReviewGateway? = null
        val base = state().snapshot!!
        models { session, _, _ -> val client = session.productClient()!!; gateway = AndroidReviewGateway(BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true), client, client.lease(), base.target) }
        runBlocking { gateway!!.save(base, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Remote editor 99")))) }
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().comparison != null }
        compose.onNodeWithTag("review-keep-local").performScrollTo().performClick()
        assertEquals(3L, state().snapshot!!.revision)
        compose.onNodeWithTag("review-save").performScrollTo().performClick(); waitRevision(4)
        compose.onNodeWithTag("review-reload").performScrollTo().performClick()
        compose.waitUntil(15_000) { !state().busy }
        assertEquals(DocumentValue.Text("Local draft 99"), state().snapshot!!.effective["seller_name"])
        compose.onNodeWithTag("review-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.waitUntil(15_000) { state().snapshot?.confirmed == true }
        val expected = state().snapshot!!
        val uri = Uri.parse("content://vn.edu.docintel.android.test.export/success")
        models { _, review, _ -> assertNotNull(review.prepareExport()); review.exportTo(AndroidExportDestination(compose.activity.contentResolver, uri)) }
        compose.waitUntil(15_000) { state().exported != null }
        assertEquals(expected.target, state().exported!!.target); assertEquals(expected.revision, state().exported!!.revision)
        compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().snapshot == null }
        compose.onNodeWithTag("review-edit-seller_name").assertDoesNotExist()
    }
}
