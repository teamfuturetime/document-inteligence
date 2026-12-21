package vn.edu.docintel.android.acceptance

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.AndroidExportDestination
import vn.edu.docintel.android.review.ExportDestination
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
        val destinationWrites = AtomicInteger()
        val countedDestination = object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                verify()
                destinationWrites.incrementAndGet()
                AndroidExportDestination(compose.activity.contentResolver, destination).write(bytes, verify)
            }
        }
        NativeWorkflowApi(compose.activity.contentResolver).use { api ->
            fun history() = api.exchange("GET", "/api/v1/documents/${expected.target.documentId}/history")
                .also { assertEquals(200, it.status) }.json.toString()
            val before = history()
            var chooserId = ""
            models { _, review, _, _ -> assertNotNull(review.prepareExport()); chooserId = review.exportRequest!!.id }
            // STARTED is PAUSE without STOP: session has not been hidden by its ON_STOP hook.
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            assertTrue(verified())
            models { session, review, _, _ ->
                review.acceptExportResult(chooserId, countedDestination, session::refresh)
                assertFalse(review.state.accessVerified)
            }
            // Let real session verification complete while Activity remains paused.
            compose.waitUntil(15_000) { verified() }
            compose.waitForIdle()
            compose.waitUntil(15_000) { !state().busy }
            assertFalse("A verified owner alone must not start export before RESUME", state().accessVerified)
            assertNull(state().exported)
            assertEquals(0, destinationWrites.get())
            assertEquals("Paused result must not export/save/confirm", before, history())

            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(20_000) { state().exported != null && !state().busy }
            val receipt = state().exported!!
            assertEquals(1, destinationWrites.get())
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
            models { session, review, _, _ ->
                review.acceptExportResult(chooserId, countedDestination, session::refresh)
                review.acceptExportResult(chooserId, countedDestination, session::refresh)
            }
            compose.waitUntil(15_000) { verified() && state().accessVerified && !state().busy }
            assertEquals("Consumed callback must not rewrite its destination", 1, destinationWrites.get())
            assertEquals(afterExport, history())
            models { session, review, _, _ ->
                assertNotNull(review.prepareExport()); chooserId = review.exportRequest!!.id
                review.acceptExportResult(chooserId, null, session::refresh)
                review.acceptExportResult(chooserId, countedDestination, session::refresh)
            }
            compose.waitUntil(15_000) { verified() && state().accessVerified && !state().busy }
            assertEquals("Canceled callback must not replay a destination", 1, destinationWrites.get())
            assertEquals(afterExport, history())
            models { _, review, _, _ -> assertNotNull(review.prepareExport()); chooserId = review.exportRequest!!.id }
            val edit = JSONObject().put("run_id", expected.target.runId).put("expected_revision", expected.revision)
                .put("expected_status", "confirmed").put("fields", JSONObject().put("total_amount",
                    JSONObject().put("is_reviewed", true).put("reviewed_value", 1)))
            assertEquals(200, api.exchange("PUT", "/api/v1/documents/${expected.target.documentId}/review", edit).status)
            val afterRemoteEdit = history()
            models { session, review, _, _ -> review.acceptExportResult(chooserId, countedDestination, session::refresh) }
            compose.waitUntil(15_000) { state().comparison?.latest?.revision == expected.revision + 1 && !state().busy }
            assertEquals(expected.revision, state().snapshot!!.revision)
            assertTrue(state().needsComparison)
            assertFalse(state().canExport)
            assertEquals("Stale persisted revision must not write the pending destination", 1, destinationWrites.get())
            assertEquals(afterRemoteEdit, history())
            models { _, review, _, _ -> review.useServerAfterComparison() }
            val remoteConfirm = JSONObject().put("run_id", expected.target.runId).put("expected_revision", expected.revision + 1)
            assertEquals(200, api.exchange("POST", "/api/v1/documents/${expected.target.documentId}/confirm", remoteConfirm).status)
            models { _, review, _, _ -> review.reload() }
            compose.waitUntil(15_000) { state().comparison?.latest?.confirmed == true && !state().busy }
            models { _, review, _, _ -> review.useServerAfterComparison() }
            assertTrue(state().canExport)
            assertEquals(expected.revision + 1, state().snapshot!!.revision)
            val beforeOwnerSwitch = history()
            var alphaOwner: String? = null
            models { session, review, _, _ ->
                alphaOwner = session.state.ownerId
                assertNotNull(review.prepareExport()); chooserId = review.exportRequest!!.id
                session.logout()
            }
            compose.waitUntil(15_000) { state().snapshot == null && !state().busy }
            models { session, _, _, _ -> session.login("beta", "synthetic-passphrase-96".toCharArray()) }
            compose.waitUntil(15_000) { var ready = false; models { session, _, _, _ -> ready = session.state.verified && !session.state.busy && session.state.ownerId != null && session.state.ownerId != alphaOwner }; ready }
            models { session, review, _, _ -> review.acceptExportResult(chooserId, countedDestination, session::refresh) }
            compose.waitUntil(15_000) { verified() && !state().busy }
            assertNull("Old owner callback must not repopulate the new workspace", state().snapshot)
            assertNull(state().exported)
            assertEquals("Old owner callback must not write", 1, destinationWrites.get())
            assertEquals(beforeOwnerSwitch, history())
            val observations = JSONObject().put("api", android.os.Build.VERSION.SDK_INT)
                .put("document_id", expected.target.documentId).put("run_id", expected.target.runId)
                .put("original_revision", expected.revision).put("remote_revision", expected.revision + 1)
                .put("destination_write_count", destinationWrites.get()).put("duplicate_write_delta", 0)
                .put("cancel_write_delta", 0).put("stale_revision_write_delta", 0).put("stale_owner_write_delta", 0)
                .put("history_after_export", JSONObject(afterExport)).put("history_after_remote_edit", JSONObject(afterRemoteEdit))
                .put("history_after_remote_confirm", JSONObject(beforeOwnerSwitch))
                .put("classification", "controlled callback and provider; real Activity/session/backend/OCR")
            val directory = java.io.File(compose.activity.cacheDir, "issue122").apply { mkdirs() }
            java.io.File(directory, "issue176-native-export-guard-observations.json").writeText(observations.toString(2), Charsets.UTF_8)
            models { session, _, _, _ -> session.logout() }
        }
    }
}
