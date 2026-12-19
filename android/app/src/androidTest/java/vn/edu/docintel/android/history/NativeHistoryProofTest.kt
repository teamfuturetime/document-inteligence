package vn.edu.docintel.android.history

import kotlinx.coroutines.runBlocking
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.*
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.session.SessionJson

/** Real Android TCP/auth/SQLite with explicitly seeded history, no OCR/write-workflow claim. */
class NativeHistoryProofTest {
    private val endpoint = BackendEndpoint(libraryProofBase, "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    private fun login(client: SessionClient, name: String) = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())
    @Test fun metadataMatchesTheAuthenticatedBackendAndLatestDoesNotFollowRunOrdering(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha"); val before = libraryProofStats()
            val library = androidLibraryGateway(endpoint, client)
            val detail = library.document(library.page(PageRequest(10, 10)).items.single())
            val target = HistoryTarget.fromDocument(detail)
            val wire = HistoryHttp(endpoint, client, client.lease()).read(target, CallCancellation())
            val raw = try { JSONObject(String(wire, Charsets.UTF_8)) } finally { wire.fill(0) }
            val snapshot = androidHistoryGateway(endpoint, client).read(target)
            val runs = raw.getJSONArray("runs"); val events = raw.getJSONArray("events")
            assertEquals(2, snapshot.runs.size); assertEquals(runs.length(), snapshot.runs.size)
            for ((index, run) in snapshot.runs.withIndex()) {
                assertEquals(runs.getJSONObject(index).getString("run_id"), run.runId)
                assertEquals(runs.getJSONObject(index).getString("created_at"), run.created.wire)
            }
            assertFalse(snapshot.isLatest(snapshot.runs.first())); assertTrue(snapshot.isLatest(snapshot.runs.last()))
            assertEquals(4, events.length()); assertEquals(events.length(), snapshot.events.size)
            assertEquals(listOf(HistoryAction.OTHER, HistoryAction.EXPORTED, HistoryAction.CONFIRMED, HistoryAction.REVIEW_SAVED), snapshot.events.map { it.action })
            assertEquals(listOf(null, 3L, 3L, 2L), snapshot.events.map { it.revision })
            for ((index, event) in snapshot.events.withIndex()) {
                assertEquals(events.getJSONObject(index).getString("run_id"), event.runId)
                assertEquals(events.getJSONObject(index).getString("occurred_at"), event.occurred.wire)
            }
            assertEquals(before.toString(), libraryProofStats().toString()); assertFalse(before.getBoolean("ocr_executed"))
        } finally { client.logout(CallCancellation()) }
    }
    @Test fun ownerSwitchRejectsOldLeaseAndKnownForeignHistoryWhileOwnPendingHistoryHasNoEvents(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha")
            val library = androidLibraryGateway(endpoint, client)
            val target = HistoryTarget.fromDocument(library.document(library.page(PageRequest(10, 10)).items.single()))
            val old = androidHistoryGateway(endpoint, client)
            login(client, "beta")
            try { old.read(target); fail("Stale lease accepted") } catch (_: SessionClient.StaleSessionException) { }
            val current = androidHistoryGateway(endpoint, client)
            try { current.read(target); fail("Foreign history accepted") } catch (denied: ReviewHttpException) { assertEquals(404, denied.status) }
            val ownLibrary = androidLibraryGateway(endpoint, client)
            val own = HistoryTarget.fromDocument(ownLibrary.document(ownLibrary.page(PageRequest()).items.single()))
            val snapshot = current.read(own)
            assertEquals(1, snapshot.runs.size); assertTrue(snapshot.events.isEmpty()); assertNotNull(client.ownerId())
        } finally { client.logout(CallCancellation()) }
    }
}
