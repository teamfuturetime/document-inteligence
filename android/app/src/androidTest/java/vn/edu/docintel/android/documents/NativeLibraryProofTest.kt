package vn.edu.docintel.android.documents

import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.review.ReviewMapping
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.DocumentValue

internal val libraryProofBase: String get() = InstrumentationRegistry.getArguments().getString("libraryProofBaseUrl") ?: "http://10.0.2.2:18182"
internal fun libraryProofStats(): JSONObject {
    val connection = URL("$libraryProofBase/__library/stats").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000; connection.readTimeout = 5000
        assertEquals(200, connection.responseCode)
        return connection.inputStream.use { JSONObject(String(it.readBytes(), Charsets.UTF_8)) }
    } finally { connection.disconnect() }
}

/** Real Android TCP/auth/SQLite; machine/review data is an explicitly seeded fixture, not native OCR. */
class NativeLibraryProofTest {
    private val endpoint = BackendEndpoint(libraryProofBase, "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    private fun login(client: SessionClient, name: String) = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())

    @Test fun twoPagesOpenThePersistedConfirmedRevisionWithoutAnyDocumentWrite(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha")
            val before = libraryProofStats()
            val gateway = androidLibraryGateway(endpoint, client)
            val first = gateway.page(PageRequest())
            assertEquals(11, first.total); assertEquals(10, first.items.size)
            val last = gateway.page(checkNotNull(first.next))
            assertEquals(1, last.items.size); assertNull(last.next)
            val row = last.items.single()
            assertEquals("a".repeat(32), row.documentId); assertEquals("confirmed", row.reviewStatus)
            val document = gateway.document(row)
            val review = ReviewMapping.fromProduct(document)
            assertTrue(review.confirmed); assertEquals(3L, review.revision)
            assertEquals(DocumentValue.Integer(0), review.effective["total_amount"])
            assertEquals(before.toString(), libraryProofStats().toString())
            assertFalse(before.getBoolean("ocr_executed"))
        } finally { client.logout(CallCancellation()) }
    }

    @Test fun ownerSwitchRejectsOldPageLeaseAndKnownForeignDocument(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha")
            val old = androidLibraryGateway(endpoint, client)
            val alpha = old.page(PageRequest(10, 10)).items.single()
            login(client, "beta")
            try { old.page(PageRequest()); fail("Stale page lease accepted") } catch (_: SessionClient.StaleSessionException) { }
            val current = androidLibraryGateway(endpoint, client)
            val beta = current.page(PageRequest())
            assertEquals(1, beta.total); assertEquals("b".repeat(32), beta.items.single().documentId)
            try { current.document(alpha); fail("Foreign detail accepted") }
            catch (denied: ReviewHttpException) { assertEquals(404, denied.status) }
            assertNotNull(client.ownerId())
        } finally { client.logout(CallCancellation()) }
    }
}
