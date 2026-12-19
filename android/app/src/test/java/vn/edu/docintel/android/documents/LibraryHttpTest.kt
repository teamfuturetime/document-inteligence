package vn.edu.docintel.android.documents

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import org.docintel.client.*
import org.junit.Assert.*
import org.junit.Test

internal val libraryEndpoint = BackendEndpoint("http://127.0.0.1:8000", "http://localhost:5173", true)
internal fun libraryClient() = SessionClient(libraryEndpoint, { _, _ ->
    ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")), byteArrayOf())
}, object : SessionCodec {
    override fun encodeLogin(name: String, password: CharArray) = byteArrayOf()
    override fun decodeSession(body: ByteArray) = SessionCodec.State("session", "a".repeat(32), "b".repeat(43))
}).also { it.login("alpha", "synthetic-test-password".toCharArray(), CallCancellation()) }

internal class LibraryConnection(private val code: Int = 200) : HttpURLConnection(URL("http://127.0.0.1:8000")) {
    var closed = false
    override fun connect() { }
    override fun usingProxy() = false
    override fun disconnect() { closed = true }
    override fun getResponseCode() = code
    override fun getHeaderField(name: String?): String? = if (name == "Content-Type") "application/json" else null
    override fun getInputStream() = ByteArrayInputStream("{}".toByteArray())
}

class LibraryHttpTest {
    @Test fun canonicalPageAndDetailPathsUseOnlyGetAndCurrentLease() {
        val client = libraryClient(); val uris = mutableListOf<URI>(); val connections = mutableListOf<LibraryConnection>()
        val http = LibraryHttp(libraryEndpoint, client, client.lease()) { uri ->
            uris.add(uri); LibraryConnection().also { connections.add(it) }
        }
        http.page(PageRequest(10, 20), CallCancellation()); http.document("d".repeat(32), CallCancellation())
        assertEquals("limit=10&offset=20", uris[0].query); assertEquals("/api/v1/documents", uris[0].path)
        assertEquals("/api/v1/documents/${"d".repeat(32)}", uris[1].path)
        for (connection in connections) {
            assertEquals("GET", connection.requestMethod); assertFalse(connection.doOutput)
            assertTrue(connection.closed); assertFalse(connection.instanceFollowRedirects); assertFalse(connection.useCaches)
            assertTrue(connection.getRequestProperty("Cookie").contains("docintel_session=synthetic"))
            assertNull(connection.getRequestProperty("X-CSRF-Token")); assertNull(connection.getRequestProperty("Origin"))
        }
    }
    @Test fun invalidIdsCanceledCallsAndStaleOwnerNeverOpenANewConnection() {
        val client = libraryClient(); val http = LibraryHttp(libraryEndpoint, client, client.lease()) { throw AssertionError("Forbidden open") }
        assertThrows(IllegalArgumentException::class.java) { http.document("../private", CallCancellation()) }
        assertThrows(IOException::class.java) { http.page(PageRequest(), CallCancellation().apply { cancel() }) }
        client.forget()
        assertThrows(SessionClient.StaleSessionException::class.java) { http.document("a".repeat(32), CallCancellation()) }
    }
}
