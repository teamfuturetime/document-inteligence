package vn.edu.docintel.android.reprocess

import java.net.URI
import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.review.ReviewHttp

/** Android TCP and production CAS/auth/SQLite; admission and completion are explicit NO-OCR controls. */
class NativeReprocessProofTest {
    @get:Rule val bounded = Timeout.seconds(60)
    @Test fun oneAcceptedPostCreatesOneNewRunAndPreservesTheOldConfirmedReview(): Unit = runBlocking {
        reprocessFixture("cleanup")
        val seed = reprocessFixture("new"); val client = reprocessClient()
        try {
            reprocessLogin(client)
            val original = readReprocessDocument(client, seed.getString("document_id"))
            val gateway = androidReprocessGateway(reprocessEndpoint, client)
            val ticket = ReprocessTicket.fromLatest(gateway.prepare(ReprocessTarget.fromDocument(original)))
            val before = reprocessFixture()
            val accepted = gateway.submit(ticket)
            assertEquals(original.documentId, accepted.documentId); assertNotEquals(original.runId, accepted.runId)
            assertEquals("queued", accepted.status); assertNull(accepted.review)
            var latest = accepted
            repeat(3) { latest = gateway.latest(ReprocessTarget.fromDocument(latest)) }
            assertEquals("succeeded", latest.status); assertEquals(accepted.runId, latest.runId)
            assertEquals(1L, latest.review!!["revision"]); assertEquals("draft", latest.review!!["review_status"])
            val fields = latest.review!!["fields"] as Map<*, *>
            assertTrue(fields.values.all { (it as Map<*, *>)["is_reviewed"] == false })
            val http = ReviewHttp(reprocessEndpoint, client, client.lease())
            val oldUri = URI.create(http.uri("/api/v1/documents/${original.documentId}").toString() + "?run_id=${original.runId}")
            val raw = http.exchange("GET", oldUri, byteArrayOf(), CallCancellation())
            val old = try { JSONObject(String(raw, Charsets.UTF_8)) } finally { raw.fill(0) }
            assertEquals(3, old.getJSONObject("review").getInt("revision")); assertEquals("confirmed", old.getJSONObject("review").getString("review_status"))
            val after = reprocessFixture()
            assertEquals(before.getInt("documents"), after.getInt("documents"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("events") + 2, after.getInt("events"))
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertTrue(after.getBoolean("controlled_admission")); assertFalse(after.getBoolean("ocr_executed"))
        } finally { client.logout(CallCancellation()); reprocessFixture("cleanup") }
    }
    @Test fun changedReadinessBlocksSubmissionWhileReadOnlyRecoveryStillWorks(): Unit = runBlocking {
        reprocessFixture("cleanup")
        val seed = reprocessFixture("new"); val client = reprocessClient()
        try {
            reprocessLogin(client)
            val target = ReprocessTarget.fromDocument(readReprocessDocument(client, seed.getString("document_id")))
            val gateway = androidReprocessGateway(reprocessEndpoint, client)
            val ticket = ReprocessTicket.fromLatest(gateway.prepare(target))
            val before = reprocessFixture(); reprocessFixture("not-ready")
            try { gateway.submit(ticket); fail("Unready backend received POST") } catch (_: ReprocessNotReadyException) { }
            assertEquals(target.runId, gateway.latest(target).runId)
            val after = reprocessFixture()
            assertEquals(before.getInt("posts"), after.getInt("posts")); assertEquals(before.getInt("runs"), after.getInt("runs"))
        } finally { reprocessFixture("ready"); client.logout(CallCancellation()); reprocessFixture("cleanup") }
    }
}
