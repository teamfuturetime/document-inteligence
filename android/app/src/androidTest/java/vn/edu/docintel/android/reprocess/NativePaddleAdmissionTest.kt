package vn.edu.docintel.android.reprocess

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.libraryProofBase
import vn.edu.docintel.android.selection.ContentImageReader
import vn.edu.docintel.android.upload.AndroidUploadGateway
import vn.edu.docintel.android.upload.UploadNotReadyException
import vn.edu.docintel.android.upload.UploadOperation

/** Actual Android content/HTTP/auth/CAS/SQLite; admission/completion explicitly simulated, no OCR. */
class NativePaddleAdmissionTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val uri = Uri.parse("content://vn.edu.docintel.android.test.images/invoice")
    private fun fixture(path: String, body: JSONObject? = null): JSONObject {
        require(URI(libraryProofBase).let { it.scheme == "http" && it.host == "10.0.2.2" })
        val connection = URL(libraryProofBase + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            assertEquals(200, connection.responseCode)
            return connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally { connection.disconnect() }
    }
    private fun profile(value: String) = fixture("/__paddle/profile", JSONObject(value))
    private fun restore() {
        profile("""{"provider_mode":"paddleocr","max_upload_bytes":5242880,"upload_media_types":["image/png","image/jpeg","application/pdf"],"supported_schemas":["hoa_don@1.0.0"],"features":{"ocr":"implemented","extraction":"implemented","persistence":"implemented"}}""")
        reprocessFixture("ready")
    }

    @Test fun acknowledgedUploadKeepsGetOnlyRecoveryAfterInputLimitsAndReadinessChange(): Unit = runBlocking {
        restore()
        val client = reprocessClient()
        val preview = ContentImageReader(resolver).read(uri)
        try {
            reprocessLogin(client)
            val before = fixture("/__paddle/stats")
            val operation = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            val gateway = AndroidUploadGateway(resolver, reprocessEndpoint, client)
            val accepted = gateway.upload(operation)
            assertEquals("queued", accepted.status)
            val metadata = (accepted.payload["run"] as Map<*, *>)["metadata"] as Map<*, *>
            assertEquals("paddleocr", metadata["local_engine"])
            profile("""{"max_upload_bytes":1,"upload_media_types":[]}""")
            try { gateway.upload(UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")); fail("Oversized new upload") }
            catch (_: UploadNotReadyException) { }
            val first = gateway.poll(operation, accepted)
            reprocessFixture("not-ready")
            val second = gateway.poll(operation, first)
            assertEquals(accepted.documentId, second.documentId)
            assertEquals(accepted.runId, second.runId)
            val after = fixture("/__paddle/stats")
            assertEquals(before.getInt("upload_posts") + 1, after.getInt("upload_posts"))
            assertEquals(before.getInt("upload_acks") + 1, after.getInt("upload_acks"))
            assertEquals(before.getInt("document_gets") + 2, after.getInt("document_gets"))
            assertFalse(after.getBoolean("ocr_executed"))
            assertFalse(after.getBoolean("google_executed"))
        } finally { preview.bitmap.recycle(); client.logout(CallCancellation()); restore() }
    }

    @Test fun staleOwnerOrChangedProfileSchemaAndFeaturesCannotDispatchAnUpload(): Unit = runBlocking {
        restore()
        val client = reprocessClient()
        val preview = ContentImageReader(resolver).read(uri)
        try {
            reprocessLogin(client)
            val before = fixture("/__paddle/stats")
            val old = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            val gateway = AndroidUploadGateway(resolver, reprocessEndpoint, client)
            reprocessLogin(client, "beta")
            try { gateway.upload(old); fail("Stale owner upload") }
            catch (_: SessionClient.StaleSessionException) { }
            reprocessLogin(client)
            for (change in listOf("""{"provider_mode":"unconfigured"}""", """{"provider_mode":"fixture"}""",
                """{"provider_mode":"paddleocr","supported_schemas":[]}""",
                """{"supported_schemas":["hoa_don@1.0.0"],"features":{}}""")) {
                profile(change)
                try { gateway.upload(UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")); fail("Changed capability upload") }
                catch (_: UploadNotReadyException) { }
            }
            restore()
            try { gateway.upload(UploadOperation(client.lease(), preview.image, "don_de_nghi", "synthetic")); fail("Unsupported application") }
            catch (_: UploadNotReadyException) { }
            assertEquals(before.getInt("upload_posts"), fixture("/__paddle/stats").getInt("upload_posts"))
        } finally { preview.bitmap.recycle(); client.logout(CallCancellation()); restore() }
    }

    @Test fun persistedInputReprocessIgnoresNewUploadBudgetAndKeepsReadOnlyRecovery(): Unit = runBlocking {
        restore()
        reprocessFixture("cleanup")
        val seed = reprocessFixture("new")
        val client = reprocessClient()
        try {
            reprocessLogin(client)
            val original = readReprocessDocument(client, seed.getString("document_id"))
            val gateway = androidReprocessGateway(reprocessEndpoint, client)
            val target = ReprocessTarget.fromDocument(original)
            profile("""{"max_upload_bytes":1,"upload_media_types":[]}""")
            val ticket = ReprocessTicket.fromLatest(gateway.prepare(target))
            val before = reprocessFixture()
            val accepted = gateway.submit(ticket)
            assertNotEquals(target.runId, accepted.runId)
            reprocessFixture("not-ready")
            var latest = gateway.latest(target)
            repeat(3) { if (!latest.terminal) latest = gateway.latest(target) }
            assertEquals(accepted.runId, latest.runId)
            assertEquals("succeeded", latest.status)
            assertEquals(1L, latest.review!!["revision"])
            val after = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            assertEquals(before.getInt("documents"), after.getInt("documents"))
            assertFalse(after.getBoolean("ocr_executed"))
        } finally { client.logout(CallCancellation()); restore(); reprocessFixture("cleanup") }
    }
}
