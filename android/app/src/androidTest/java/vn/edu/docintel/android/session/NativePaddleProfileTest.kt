package vn.edu.docintel.android.session

import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.PageRequest
import vn.edu.docintel.android.documents.androidLibraryGateway
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.review.ReviewMapping
import vn.edu.docintel.android.upload.DocumentValue

/** Real HTTP/session/SQLite behind controlled operational metadata; no Paddle inference. */
class NativePaddleProfileTest {
    private fun base(unavailable: Boolean = false): String {
        val key = if (unavailable) "paddleUnavailableBaseUrl" else "paddleProfileBaseUrl"
        val value = requireNotNull(InstrumentationRegistry.getArguments().getString(key))
        val uri = URI(value)
        require(uri.scheme == "http" && uri.host == "10.0.2.2")
        return value
    }

    private fun stats(base: String, path: String = "/__library/stats"): JSONObject {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            assertEquals(200, connection.responseCode)
            return connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally { connection.disconnect() }
    }

    private fun assertReadOnly(base: String, before: JSONObject) {
        val after = stats(base)
        for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) {
            assertEquals(key, before.getInt(key), after.getInt(key))
        }
        assertFalse(after.getBoolean("ocr_executed"))
        val invoice = stats(base, "/__invoice219/stats")
        assertEquals(0, invoice.getInt("export_gets"))
        assertEquals(0, invoice.getInt("export_events"))
    }

    @Test fun readyProfileCanLoginAndReadPersistedV1AndV2WithoutInference(): Unit = runBlocking {
        val base = base()
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val session = PlatformSessionGateway(endpoint)
        val before = stats(base)
        try {
            val status = session.probe()
            assertEquals("paddleocr", status.providerMode)
            assertTrue(status.ready)
            assertTrue(status.ocrReady)
            assertEquals("session", status.authMode)
            assertEquals(setOf("hoa_don@1.0.0"), status.supportedSchemas)
            session.refresh()
            session.login("alpha", "synthetic-passphrase-96".toCharArray())
            val library = androidLibraryGateway(endpoint, session.productClient())
            val rows = library.page(PageRequest(100)).items
            val v1 = library.document(rows.single { it.documentId == "a".repeat(32) })
            val v2 = library.document(rows.single { it.documentId == "8".repeat(32) })
            assertNull(v1.invoice)
            assertNotNull(v2.invoice)
            val review = ReviewMapping.fromProduct(v1)
            assertTrue(review.confirmed)
            assertEquals(3L, review.revision)
            assertEquals(DocumentValue.Integer(0), review.effective["total_amount"])
            assertTrue(ReviewMapping.fromProduct(v2).confirmed)
            assertReadOnly(base, before)
        } finally { session.prepareLogout().use { it.send() } }
    }

    @Test fun unavailableProfileRemainsUnavailableButPersistedDocumentsRemainReadable(): Unit = runBlocking {
        val base = base(unavailable = true)
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val session = PlatformSessionGateway(endpoint)
        val before = stats(base)
        try {
            val status = session.probe()
            assertEquals("paddleocr", status.providerMode)
            assertFalse(status.ready)
            assertFalse(status.ocrReady)
            session.login("alpha", "synthetic-passphrase-96".toCharArray())
            val library = androidLibraryGateway(endpoint, session.productClient())
            val row = library.page(PageRequest(100)).items.single { it.documentId == "a".repeat(32) }
            assertTrue(ReviewMapping.fromProduct(library.document(row)).confirmed)
            assertReadOnly(base, before)
        } finally { session.prepareLogout().use { it.send() } }
    }

    @Test fun ownerSwitchStillRejectsOldLeaseAndForeignDocument(): Unit = runBlocking {
        val base = base()
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val session = PlatformSessionGateway(endpoint)
        val before = stats(base)
        try {
            session.probe()
            session.login("alpha", "synthetic-passphrase-96".toCharArray())
            val old = androidLibraryGateway(endpoint, session.productClient())
            val alpha = old.page(PageRequest(100)).items.single { it.documentId == "a".repeat(32) }
            session.login("beta", "synthetic-passphrase-96".toCharArray())
            try { old.page(PageRequest()); fail("Stale owner lease accepted") }
            catch (_: SessionClient.StaleSessionException) { }
            val current = androidLibraryGateway(endpoint, session.productClient())
            assertEquals("b".repeat(32), current.page(PageRequest()).items.single().documentId)
            try { current.document(alpha); fail("Foreign detail accepted") }
            catch (denied: ReviewHttpException) { assertEquals(404, denied.status) }
            assertReadOnly(base, before)
        } finally { session.prepareLogout().use { it.send() } }
    }
}
