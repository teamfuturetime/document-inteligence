package vn.edu.docintel.android.review

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.ContentImageReader
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.*

/** Android TCP → production review/CAS/confirm/export routes in disposable SQLite/native OCR backend. */
class NativeReviewProofTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson()).also {
        it.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
    }
    private suspend fun upload(client: SessionClient): ReviewTarget {
        val preview = ContentImageReader(resolver).read(Uri.parse("content://vn.edu.docintel.android.test.images/invoice"))
        try {
            val operation = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            val gateway = AndroidUploadGateway(resolver, endpoint, client)
            var result = gateway.upload(operation)
            withTimeout(90_000) { while (!result.terminal) { delay(200); result = gateway.poll(operation, result) } }
            assertEquals("succeeded", result.status)
            return ReviewTarget(result.documentId, result.runId, result.sha256, result.documentType)
        } finally { preview.bitmap.recycle() }
    }
    private fun fields(amount: Long = 120000) = mapOf(
        "invoice_number" to ReviewDecision(true, DocumentValue.Text("SYNTHETIC-99")),
        "invoice_date" to ReviewDecision(true, DocumentValue.Text("2026-12-05")),
        "seller_name" to ReviewDecision(true, DocumentValue.Text("Công ty kiểm thử")),
        "total_amount" to ReviewDecision(true, DocumentValue.Integer(amount)),
        "currency" to ReviewDecision(true, DocumentValue.Text("VND")),
    )
    @Test fun persistedNullZeroCasConfirmAndExactExportUseRealBackend() = runBlocking<Unit> {
        val client = client()
        try {
            val target = upload(client)
            val gateway = AndroidReviewGateway(endpoint, client, client.lease(), target)
            val original = gateway.load(); assertEquals(1L, original.revision)
            val zero = gateway.save(original, fields(0))
            assertEquals(DocumentValue.Integer(0), zero.effective["total_amount"])
            assertEquals(original.machine, zero.machine)
            val deleted = gateway.save(zero, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Missing)))
            val reloaded = gateway.load()
            assertEquals(deleted, reloaded); assertTrue(reloaded.decisions.getValue("seller_name").isReviewed)
            assertEquals(DocumentValue.Missing, reloaded.decisions.getValue("seller_name").value)
            assertEquals(DocumentValue.Missing, reloaded.effective["seller_name"])
            assertFalse(reloaded.valid)
            val valid = gateway.save(reloaded, fields())
            assertTrue(valid.valid)
            // Independent editor writes R+1 before our stale editor attempts a write.
            val other = AndroidReviewGateway(endpoint, client, client.lease(), target)
            val remote = other.save(valid, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Editor B"))))
            try { gateway.save(valid, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Editor A")))); fail("CAS must reject stale revision") }
            catch (conflict: ReviewHttpException) { assertEquals(409, conflict.status) }
            assertEquals(remote, gateway.load())
            val resolved = gateway.save(gateway.load(), mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Manual decision"))))
            try { gateway.confirm(remote); fail("Stale confirmation must fail") }
            catch (conflict: ReviewHttpException) { assertEquals(409, conflict.status) }
            val confirmed = gateway.confirm(resolved)
            assertEquals(resolved.revision, confirmed.revision); assertTrue(confirmed.confirmed)
            try { gateway.save(resolved, fields()); fail("Status CAS must reject stale draft after confirm at same revision") }
            catch (conflict: ReviewHttpException) { assertEquals(409, conflict.status) }
            val bytes = gateway.export(confirmed)
            try {
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                assertEquals(target.documentId, json.getString("document_id")); assertEquals(target.runId, json.getString("run_id"))
                assertEquals(confirmed.revision, json.getLong("revision")); assertEquals("confirmed", json.getString("review_status"))
                assertEquals("Manual decision", json.getJSONObject("data").getString("seller_name"))
                val destination = Uri.parse("content://vn.edu.docintel.android.test.export/success")
                AndroidExportDestination(resolver, destination).write(bytes, gateway::verify)
                assertArrayEquals(bytes, resolver.openInputStream(destination)!!.use { it.readBytes() })
            } finally { bytes.fill(0) }
            // A new persisted revision makes the old export receipt unusable.
            gateway.save(confirmed, fields(1))
            try { gateway.export(confirmed); fail("Old export revision must be rejected") }
            catch (conflict: ReviewHttpException) { assertEquals(409, conflict.status) }
        } finally { client.logout(CallCancellation()) }
    }
    @Test fun ownerSwitchInvalidatesOldReviewLeaseAndForeignReadsWritesExport() = runBlocking<Unit> {
        val client = client()
        try {
            val target = upload(client); val old = AndroidReviewGateway(endpoint, client, client.lease(), target)
            val base = old.load()
            val beta = client.login("beta", "synthetic-passphrase-96".toCharArray(), CallCancellation()).userId
            assertThrows(SessionClient.StaleSessionException::class.java) { runBlocking { old.save(base, fields()) } }
            val foreign = AndroidReviewGateway(endpoint, client, client.lease(), target)
            for (operation in listOf<suspend () -> Any>({ foreign.load() }, { foreign.save(base, fields()) }, { foreign.confirm(base) })) {
                try { operation(); fail("Foreign owner must be denied") }
                catch (denied: ReviewHttpException) { assertTrue(denied.status == 404 || denied.status == 403) }
            }
            val http = ReviewHttp(endpoint, client, client.lease())
            try {
                val export = java.net.URI.create(http.uri("/api/v1/documents/${target.documentId}/export").toASCIIString() + "?run_id=${target.runId}&revision=${base.revision}")
                http.exchange("GET", export, byteArrayOf(), CallCancellation())
                fail("Backend export route must independently deny a foreign owner")
            } catch (denied: ReviewHttpException) { assertTrue(denied.status == 404 || denied.status == 403) }
            assertEquals(beta, client.refresh(CallCancellation()).userId)
        } finally { client.logout(CallCancellation()) }
    }
}
