package vn.edu.docintel.android.review

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import org.docintel.client.*
import org.junit.Assert.*
import org.junit.Test

class ReviewHttpTest {
    private val endpoint = BackendEndpoint("http://127.0.0.1:8000", "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, { _, _ ->
        ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=test; Path=/api/v1")), byteArrayOf())
    }, object : SessionCodec {
        override fun encodeLogin(name: String, password: CharArray) = byteArrayOf()
        override fun decodeSession(body: ByteArray) = SessionCodec.State("session", "a".repeat(32), "b".repeat(43))
    }).also { it.login("alpha", "synthetic-passphrase".toCharArray(), CallCancellation()) }
    private class Connection(val code: Int = 200, val bytes: ByteArray = "{}".toByteArray(), val declared: String? = null, val responseContentType: String? = "application/json") : HttpURLConnection(URL("http://127.0.0.1:8000")) {
        val output = ByteArrayOutputStream(); var closed = false
        override fun connect() { }
        override fun usingProxy() = false
        override fun disconnect() { closed = true }
        override fun getOutputStream() = output
        override fun getInputStream() = ByteArrayInputStream(bytes)
        override fun getErrorStream() = ByteArrayInputStream(bytes)
        override fun getResponseCode() = code
        override fun getHeaderField(name: String?) = when (name) { "Content-Length" -> declared; "Content-Type" -> responseContentType; else -> null }
    }
    @Test fun putSendsExactJsonWithLeaseHeadersOnceAndCloses() {
        val client = client(); val connection = Connection(); var calls = 0
        val http = ReviewHttp(endpoint, client, client.lease(), { calls++; connection })
        val body = ReviewRequests.save(reviewFixture(), mapOf("seller_name" to ReviewDecision(true, vn.edu.docintel.android.upload.DocumentValue.Missing)))
        assertArrayEquals("{}".toByteArray(), http.exchange("PUT", http.uri("/api/v1/documents/${"d".repeat(32)}/review"), body, CallCancellation()))
        assertArrayEquals(body, connection.output.toByteArray()); assertEquals("PUT", connection.requestMethod)
        assertEquals("docintel", connection.getRequestProperty("X-Requested-With")); assertEquals("b".repeat(43), connection.getRequestProperty("X-CSRF-Token"))
        assertTrue(connection.getRequestProperty("Cookie").contains("docintel_session=test"))
        assertEquals(1, calls); assertTrue(connection.closed); assertFalse(connection.instanceFollowRedirects)
    }
    @Test fun rejectsRedirectDeclaredAndStreamingOversizeOrWrongContentType() {
        for (connection in listOf(Connection(302), Connection(declared = "2097153"), Connection(bytes = ByteArray(2097153)), Connection(responseContentType = "text/html"), Connection(declared = "-1"))) {
            val client = client(); var calls = 0
            val http = ReviewHttp(endpoint, client, client.lease(), { calls++; connection })
            assertThrows(IOException::class.java) { http.exchange("GET", http.uri("/api/v1/documents/${"d".repeat(32)}"), byteArrayOf(), CallCancellation()) }
            assertEquals(1, calls); assertTrue(connection.closed)
        }
    }
    @Test fun status409IsNotReplayedAnd401InvalidatesOnlyCurrentLease() {
        val client = client(); val connection = Connection(409); var calls = 0
        val http = ReviewHttp(endpoint, client, client.lease(), { calls++; connection })
        val error = assertThrows(ReviewHttpException::class.java) { http.exchange("POST", http.uri("/api/v1/documents/${"d".repeat(32)}/confirm"), "{}".toByteArray(), CallCancellation()) }
        assertEquals(409, error.status); assertEquals(1, calls); assertNotNull(client.ownerId())
        val unauthorized = ReviewHttp(endpoint, client, client.lease(), { Connection(401) })
        assertThrows(SessionClient.StatusException::class.java) { unauthorized.exchange("GET", http.uri("/api/v1/documents/${"d".repeat(32)}"), byteArrayOf(), CallCancellation()) }
        assertNull(client.ownerId())
    }
    @Test fun staleLeaseForeignBackendAndCanceledCallNeverOpenConnection() {
        val client = client(); val lease = client.lease()
        val http = ReviewHttp(endpoint, client, lease, { throw AssertionError("Forbidden connection opened") })
        assertThrows(IOException::class.java) { http.exchange("GET", URI("http://127.0.0.1:9999/api/v1/documents"), byteArrayOf(), CallCancellation()) }
        val cancellation = CallCancellation().apply { cancel() }
        assertThrows(IOException::class.java) { http.exchange("GET", http.uri("/api/v1/documents"), byteArrayOf(), cancellation) }
        client.forget()
        assertThrows(SessionClient.StaleSessionException::class.java) { http.exchange("GET", http.uri("/api/v1/documents"), byteArrayOf(), CallCancellation()) }
    }
}
