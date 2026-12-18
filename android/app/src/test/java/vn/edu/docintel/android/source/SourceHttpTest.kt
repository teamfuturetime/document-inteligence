package vn.edu.docintel.android.source

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.docintel.client.*
import org.junit.Assert.*
import org.junit.Test

internal val sourceEndpoint = BackendEndpoint("http://127.0.0.1:8000", "http://localhost:5173", true)
internal fun sourceClient(endpoint: BackendEndpoint = sourceEndpoint) = SessionClient(endpoint, { _, _ ->
    ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")), byteArrayOf())
}, object : SessionCodec {
    override fun encodeLogin(name: String, password: CharArray) = byteArrayOf()
    override fun decodeSession(body: ByteArray) = SessionCodec.State("session", "a".repeat(32), "b".repeat(43))
}).also { it.login("alpha", "synthetic-test-password".toCharArray(), CallCancellation()) }

internal open class SourceConnection(
    val code: Int = 200, val bytes: ByteArray = byteArrayOf(1, 2, 3),
    val headers: Map<String, String> = mapOf("Content-Type" to "image/png"),
) : HttpURLConnection(URL("http://127.0.0.1:8000")) {
    var disconnected = false; var reads = 0; var streamCloses = 0
    override fun connect() { }
    override fun usingProxy() = false
    override fun disconnect() { disconnected = true }
    override fun getResponseCode() = code
    override fun getHeaderField(name: String?) = headers[name]
    override fun getInputStream(): ByteArrayInputStream {
        reads++
        return object : ByteArrayInputStream(bytes) { override fun close() { streamCloses++; super.close() } }
    }
}

class SourceHttpTest {
    private val target = SourceTarget.fromProduct(sourceProduct())
    @Test fun sourceGetUsesOnlyCurrentCookieAtTheCanonicalDocumentPath() {
        val client = sourceClient(); val connection = SourceConnection(); var calls = 0
        val http = SourceHttp(sourceEndpoint, client, client.lease(), { uri ->
            assertEquals("/api/v1/documents/${target.review.documentId}/image", uri.path); calls++; connection
        })
        assertArrayEquals(connection.bytes, http.image(target, CallCancellation()))
        assertEquals("GET", connection.requestMethod)
        assertEquals("image/png", connection.getRequestProperty("Accept"))
        assertEquals("identity", connection.getRequestProperty("Accept-Encoding"))
        assertTrue(connection.getRequestProperty("Cookie").contains("docintel_session=synthetic"))
        assertNull(connection.getRequestProperty("X-CSRF-Token")); assertNull(connection.getRequestProperty("Origin"))
        assertFalse(connection.doOutput); assertFalse(connection.useCaches); assertFalse(connection.instanceFollowRedirects)
        assertTrue(connection.disconnected); assertEquals(1, connection.streamCloses); assertEquals(1, calls)
    }
    @Test fun rejectsRedirectErrorsMimeEncodingAndLengthBeforeReadingTheBody() {
        for (connection in listOf(SourceConnection(302), SourceConnection(404), SourceConnection(500),
            SourceConnection(headers = emptyMap()), SourceConnection(headers = mapOf("Content-Type" to "text/html")),
            SourceConnection(headers = mapOf("Content-Type" to "image/png", "Content-Encoding" to "gzip")),
            SourceConnection(headers = mapOf("Content-Type" to "image/png", "Content-Length" to "${SourceLimits.MAX_BYTES + 1L}")),
            SourceConnection(headers = mapOf("Content-Type" to "image/png", "Content-Length" to "-1")))) {
            val client = sourceClient()
            val http = SourceHttp(sourceEndpoint, client, client.lease(), { connection })
            assertThrows(IOException::class.java) { http.image(target, CallCancellation()) }
            assertTrue(connection.disconnected); assertEquals(0, connection.reads)
        }
    }
    @Test fun rejectsTruncationAndInvalidatesCurrent401WithoutRetry() {
        val client = sourceClient(); val truncated = SourceConnection(headers = mapOf("Content-Type" to "image/png", "Content-Length" to "4"))
        assertThrows(IOException::class.java) { SourceHttp(sourceEndpoint, client, client.lease(), { truncated }).image(target, CallCancellation()) }
        assertEquals(1, truncated.streamCloses); assertTrue(truncated.disconnected)
        val unauthorized = SourceConnection(401)
        assertThrows(SessionClient.StatusException::class.java) { SourceHttp(sourceEndpoint, client, client.lease(), { unauthorized }).image(target, CallCancellation()) }
        assertNull(client.ownerId()); assertTrue(unauthorized.disconnected); assertEquals(0, unauthorized.reads)
    }
    @Test fun canceledOrStaleLeasesNeverOpenAConnection() {
        val client = sourceClient(); val lease = client.lease()
        val http = SourceHttp(sourceEndpoint, client, lease, { throw AssertionError("Forbidden open") })
        assertThrows(IOException::class.java) { http.image(target, CallCancellation().apply { cancel() }) }
        client.forget()
        assertThrows(SessionClient.StaleSessionException::class.java) { http.image(target, CallCancellation()) }
    }
    @Test fun declaredAndChunkedBodiesHonorTheDeviceSpecificBudget() {
        for (declared in listOf(false, true)) {
            val client = sourceClient()
            val headers = if (declared) mapOf("Content-Type" to "image/png", "Content-Length" to "3") else mapOf("Content-Type" to "image/png")
            val connection = SourceConnection(headers = headers)
            val http = SourceHttp(sourceEndpoint, client, client.lease(), { connection }, maxBytes = 2)
            assertThrows(IOException::class.java) { http.image(target, CallCancellation()) }
            assertTrue(connection.disconnected)
            assertEquals(if (declared) 0 else 1, connection.reads)
        }
    }
}
