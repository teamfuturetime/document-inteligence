package vn.edu.docintel.android.acceptance

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import vn.edu.docintel.android.selection.ContentImageReader
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.AndroidUploadGateway
import vn.edu.docintel.android.upload.ProductDocument
import vn.edu.docintel.android.upload.ProductJson
import vn.edu.docintel.android.upload.UploadOperation

/** Test-only bounded API harness; it never supplies OCR gold or bypasses backend auth. */
internal class NativeWorkflowApi(private val resolver: ContentResolver) : AutoCloseable {
    private val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
    val session = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    init { login("alpha") }

    fun login(name: String) = session.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())

    suspend fun uploadInvoice(): ProductDocument {
        val image = ContentImageReader(resolver).read(Uri.parse("content://vn.edu.docintel.android.test.images/invoice"))
        try {
            val operation = UploadOperation(session.lease(), image.image, "hoa_don", "synthetic")
            val gateway = AndroidUploadGateway(resolver, endpoint, session)
            return withTimeout(90_000) {
                var result = gateway.upload(operation)
                while (!result.terminal) { delay(200); result = gateway.poll(operation, result) }
                check(result.status == "succeeded") { "Native OCR did not succeed" }
                result
            }
        } finally { image.bitmap.recycle() }
    }

    fun exchange(method: String, path: String, body: JSONObject? = null, query: Map<String, String> = emptyMap()): NativeResponse {
        require(method in setOf("GET", "POST", "PUT"))
        val suffix = query.entries.joinToString("&") { URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val uri = URI.create(endpoint.api(path).toASCIIString() + if (suffix.isEmpty()) "" else "?$suffix")
        val lease = session.lease()
        session.verifyDestination(lease, uri)
        val connection = uri.toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 10_000; connection.readTimeout = 10_000
            lease.headers().forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (method != "GET") {
                val bytes = (body?.toString() ?: "{}").toByteArray(Charsets.UTF_8)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true; connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            session.verify(lease, status)
            if (status in 300..399) throw IOException("Native acceptance redirect rejected")
            val output = ByteArrayOutputStream()
            (if (status >= 400) connection.errorStream else connection.inputStream)?.use { stream ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > ProductJson.MAX_RESPONSE_BYTES) throw IOException("Native response exceeds cap")
                    output.write(buffer, 0, count)
                }
            }
            session.verify(lease, status)
            val bytes = output.toByteArray()
            return NativeResponse(status, if (bytes.isEmpty()) JSONObject() else JSONObject(String(bytes, Charsets.UTF_8)))
        } finally { connection.disconnect() }
    }

    override fun close() {
        try { if (session.ownerId() != null) session.logout(CallCancellation()) }
        finally { session.forget() }
    }
}

internal class NativeResponse(val status: Int, val json: JSONObject) {
    override fun toString() = "NativeResponse[status=$status, body redacted]"
}
