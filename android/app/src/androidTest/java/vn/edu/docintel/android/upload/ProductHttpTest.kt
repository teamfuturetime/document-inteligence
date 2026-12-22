package vn.edu.docintel.android.upload

import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.SessionJson

class ProductHttpTest {
    private val endpoint = BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true)
    private fun session(): SessionClient = SessionClient(endpoint, { _, _ ->
        val json = """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}"""
        ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")), json.toByteArray())
    }, SessionJson()).also { it.login("alpha", "synthetic-passphrase".toCharArray(), CallCancellation()) }
    private fun operation(client: SessionClient) = UploadOperation(client.lease(),
        SelectedImage(Uri.parse("content://controlled/test"), "image/png", null, 3, "c".repeat(64)), "hoa_don", "synthetic")
    private val response = """{"document_id":"${"d".repeat(32)}","latest_run_id":"${"e".repeat(32)}","document_type":"hoa_don","data_origin":"synthetic","input_sha256":"${"c".repeat(64)}","status":"queued","is_latest_run":true,"definitions":[],"run":{"run_id":"${"e".repeat(32)}","status":"queued","fields":[]},"review":null}""".toByteArray()
    private class Connection(val status: Int, val bytes: ByteArray, private val declared: String? = null) : HttpURLConnection(URL("http://10.0.2.2:8000")) {
        val sent = ByteArrayOutputStream()
        var closed = false
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() { closed = true }
        override fun getResponseCode() = status
        override fun getInputStream() = ByteArrayInputStream(bytes)
        override fun getErrorStream() = ByteArrayInputStream(bytes)
        override fun getOutputStream() = sent
        override fun getHeaderField(name: String?): String? = if (name == "Content-Length") declared else null
    }

    @Test fun sendsRawBytesOnceWithStableKeyAndEncodedQuery() {
        val session = session(); val operation = operation(session)
        val connection = Connection(202, response)
        var count = 0
        val http = ProductHttp(endpoint, session, { uri ->
            count++; assertEquals("document_type=hoa_don&data_origin=synthetic&filename=document.png", uri.rawQuery); connection
        })
        assertEquals("queued", http.upload(operation, byteArrayOf(1, 2, 3), CallCancellation()).status)
        assertArrayEquals(byteArrayOf(1, 2, 3), connection.sent.toByteArray())
        assertEquals(operation.key, connection.getRequestProperty("Idempotency-Key"))
        assertEquals("image/png", connection.getRequestProperty("Content-Type"))
        assertEquals(1, count); assertTrue(connection.closed); assertFalse(connection.instanceFollowRedirects)
    }

    @Test fun rejectsRedirectOversizedResponseAndStaleLeaseWithoutReplay() {
        for (connection in listOf(Connection(302, byteArrayOf()), Connection(202, response, "2097153"))) {
            val session = session(); var count = 0
            val http = ProductHttp(endpoint, session, { count++; connection })
            assertThrows(IOException::class.java) { http.upload(operation(session), byteArrayOf(1, 2, 3), CallCancellation()) }
            assertEquals(1, count); assertTrue(connection.closed)
        }
        val session = session(); val old = operation(session); session.forget()
        val http = ProductHttp(endpoint, session, { throw AssertionError("Stale lease opened a connection") })
        assertThrows(SessionClient.StaleSessionException::class.java) { http.upload(old, byteArrayOf(1, 2, 3), CallCancellation()) }
    }

    @Test fun admissionRequiresRealReadyProviderAndAdvertisedLimits() {
        val operation = operation(session())
        val ready = BackendStatus(true, true, "session", providerMode = "tesseract",
            supportedSchemas = setOf("hoa_don@1.0.0"),
            features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
        assertThrows(UploadNotReadyException::class.java) { checkAdmission(BackendStatus(false, false, "session"), operation) }
        assertThrows(UploadNotReadyException::class.java) { checkAdmission(ready.copy(providerMode = "fixture"), operation) }
        assertThrows(UploadNotReadyException::class.java) { checkAdmission(ready.copy(maxUploadBytes = 2), operation) }
        checkAdmission(ready, operation)
        // Google-only capabilities must not reach the still-Local upload transport.
        assertThrows(UploadNotReadyException::class.java) {
            checkAdmission(BackendStatus(true, false, "session", geminiModel = "gemini-example", googleMetadataComplete = true,
                supportedSchemas = setOf("hoa_don@2.0.0")), operation)
        }
    }
}
