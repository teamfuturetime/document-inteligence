package vn.edu.docintel.android.acceptance

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.AndroidExportDestination
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.AndroidUploadGateway
import vn.edu.docintel.android.upload.UploadOperation
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.UploadViewModel

/** Controlled result delivery while STARTED, with real Activity/session/backend/SAF I/O.
 * VM-driven native setup and a test-provider URI; actual DocumentsUI is a separate test.
 */
class NativeExportResultTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private fun models(block: (SessionViewModel, ReviewViewModel, SelectionViewModel, UploadViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[ReviewViewModel::class.java],
            store[SelectionViewModel::class.java], store[UploadViewModel::class.java])
    }
    private fun state(): ReviewUiState { var result = ReviewUiState(); models { _, review, _, _ -> result = review.state }; return result }
    private fun verified(): Boolean { var result = false; models { session, _, _, _ -> result = session.state.verified && !session.state.busy }; return result }

    @Test fun resultBeforeResumeStaysPendingUntilResumedOwnerAndRevisionAreVerified() {
        models { session, _, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { verified() }
        models { session, _, _, _ -> session.login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(15_000) { var ready = false; models { session, _, _, _ -> ready = session.state.ownerId != null }; ready }
        compose.waitForIdle()
        models { _, _, selection, _ -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        compose.waitUntil(15_000) { var ready = false; models { _, _, selection, _ -> ready = selection.state is SelectionState.Ready }; ready }
        models { session, _, selection, upload ->
            val client = checkNotNull(session.productClient())
            val image = (selection.state as SelectionState.Ready).value.image
            upload.start(UploadOperation(client.lease(), image, "hoa_don", "synthetic"),
                AndroidUploadGateway(compose.activity.contentResolver, session.settings.endpoint(true), client))
        }
        compose.waitUntil(90_000) { state().snapshot != null && !state().busy }
        models { _, review, _, upload ->
            assertEquals(UploadPhase.SUCCEEDED, upload.state.phase)
            review.edit("total_amount", "0"); review.save()
        }
        compose.waitUntil(15_000) { state().snapshot?.revision == 2L && !state().busy }
        models { _, review, _, _ -> review.confirm() }
        compose.waitUntil(15_000) { state().canExport }
        val expected = state().snapshot!!
        val destination = Uri.parse("content://vn.edu.docintel.android.test.export/success")
        NativeWorkflowApi(compose.activity.contentResolver).use { api ->
            fun history() = api.exchange("GET", "/api/v1/documents/${expected.target.documentId}/history")
                .also { assertEquals(200, it.status) }.json.toString()
            val before = history()
            models { _, review, _, _ -> assertNotNull(review.prepareExport()) }
            // STARTED is PAUSE without STOP: session has not been hidden by its ON_STOP hook.
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            assertTrue(verified())
            models { session, review, _, _ ->
                review.acceptExportResult(AndroidExportDestination(compose.activity.contentResolver, destination), session::refresh)
                assertFalse(review.state.accessVerified)
            }
            // Let real session verification complete while Activity remains paused.
            compose.waitUntil(15_000) { verified() }
            compose.waitForIdle()
            compose.waitUntil(15_000) { !state().busy }
            assertFalse("A verified owner alone must not start export before RESUME", state().accessVerified)
            assertNull(state().exported)
            assertEquals("Paused result must not export/save/confirm", before, history())

            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(20_000) { state().exported != null && !state().busy }
            val receipt = state().exported!!
            val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
            val bytes = resolver.openInputStream(destination)!!.use { it.readBytes() }
            assertEquals(receipt.sizeBytes, bytes.size)
            assertEquals(receipt.sha256, MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            assertEquals(expected.target.documentId, json.getString("document_id"))
            assertEquals(expected.revision, json.getLong("revision"))
            assertEquals(0L, json.getJSONObject("data").getLong("total_amount"))
            val afterExport = history()
            models { session, _, _, _ -> session.refresh() }
            compose.waitUntil(15_000) { verified() && state().accessVerified && !state().busy }
            assertEquals("Later read-only refresh must not replay the export", afterExport, history())
            models { session, _, _, _ -> session.logout() }
        }
    }
}
