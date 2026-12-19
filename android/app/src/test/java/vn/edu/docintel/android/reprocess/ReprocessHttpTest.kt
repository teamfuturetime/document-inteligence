package vn.edu.docintel.android.reprocess

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.libraryClient
import vn.edu.docintel.android.documents.libraryEndpoint
import vn.edu.docintel.android.review.ReviewHttpException

internal class ReprocessConnection(private val code: Int = 202) : HttpURLConnection(URL("http://127.0.0.1:8000")) {
    val sent = ByteArrayOutputStream(); var closed = false
    override fun connect() { }
    override fun usingProxy() = false
    override fun disconnect() { closed = true }
    override fun getResponseCode() = code
    override fun getOutputStream() = sent
    override fun getHeaderField(name: String?): String? = if (name == "Content-Type") "application/json" else null
    override fun getInputStream() = ByteArrayInputStream("{}".toByteArray())
}
class ReprocessHttpTest {
    @Test fun explicitCasPostUsesJsonCsrfOriginAndCurrentCookieWithoutAnUploadKey() {
        val client = libraryClient(); val connection = ReprocessConnection(); var uri: URI? = null
        val http = ReprocessHttp(libraryEndpoint, client, client.lease()) { uri = it; connection }
        val ticket = ReprocessTicket.fromLatest(reprocessDocument())
        assertArrayEquals("{}".toByteArray(), http.submit(ticket, CallCancellation()))
        assertEquals("/api/v1/documents/${ticket.target.documentId}/runs", uri!!.path)
        assertEquals("POST", connection.requestMethod); assertNull(uri!!.query)
        assertEquals(ticket.body().toString(Charsets.UTF_8), connection.sent.toString("UTF-8"))
        assertEquals("application/json", connection.getRequestProperty("Content-Type"))
        assertEquals("http://localhost:5173", connection.getRequestProperty("Origin"))
        assertNotNull(connection.getRequestProperty("X-CSRF-Token")); assertNotNull(connection.getRequestProperty("Cookie"))
        assertNull(connection.getRequestProperty("Idempotency-Key")); assertTrue(connection.closed)
        assertFalse(connection.instanceFollowRedirects); assertFalse(connection.useCaches)
    }
    @Test fun postMustBe202AndLatestMustBe200WhileRedirectsStayRejected() {
        val client = libraryClient(); val ticket = ReprocessTicket.fromLatest(reprocessDocument())
        for (code in listOf(200, 409, 503)) {
            val http = ReprocessHttp(libraryEndpoint, client, client.lease()) { ReprocessConnection(code) }
            val failure = assertThrows(ReviewHttpException::class.java) { http.submit(ticket, CallCancellation()) }
            assertEquals(code, failure.status)
        }
        val wrongGet = ReprocessHttp(libraryEndpoint, client, client.lease()) { ReprocessConnection(202) }
        assertThrows(ReviewHttpException::class.java) { wrongGet.latest(ticket.target, CallCancellation()) }
        val redirected = ReprocessHttp(libraryEndpoint, client, client.lease()) { ReprocessConnection(307) }
        assertThrows(IOException::class.java) { redirected.submit(ticket, CallCancellation()) }
    }
}
