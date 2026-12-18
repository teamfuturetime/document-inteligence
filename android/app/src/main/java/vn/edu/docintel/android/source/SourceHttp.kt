package vn.edu.docintel.android.source

import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient

class SourceHttpException(val status: Int) : IOException("Source request rejected (HTTP $status)")

/** GET only, one exchange, private RAM response; never follows a server-provided image URL. */
class SourceHttp(
    private val endpoint: BackendEndpoint,
    private val client: SessionClient,
    private val lease: SessionClient.Lease,
    private val open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection },
    private val nanoTime: () -> Long = System::nanoTime,
    private val timeoutMillis: Int = SourceLimits.TIMEOUT_MILLIS.toInt(),
    private val maxBytes: Int = SourceLimits.downloadBudget(),
) {
    init { require(timeoutMillis in 1..30_000 && maxBytes in 1..SourceLimits.MAX_BYTES) }
    fun verify() = client.verify(lease, 0)

    fun image(target: SourceTarget, cancellation: CallCancellation): ByteArray {
        val uri = endpoint.api("/api/v1/documents/${target.review.documentId}/image")
        client.verifyDestination(lease, uri)
        cancellation.check()
        val start = nanoTime()
        fun current(status: Int = 0) {
            cancellation.check(); client.verify(lease, status)
            if (nanoTime() - start >= timeoutMillis * 1_000_000L) throw InterruptedIOException("Source deadline exceeded")
        }
        current()
        val connection = open(uri)
        try {
            cancellation.attach(connection)
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false; connection.useCaches = false
            connection.connectTimeout = timeoutMillis; connection.readTimeout = timeoutMillis
            lease.headers().filterKeys { it.equals("Cookie", ignoreCase = true) }
                .forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.setRequestProperty("Accept", "image/png")
            connection.setRequestProperty("Accept-Encoding", "identity")
            current()
            val status = connection.responseCode
            current(status)
            if (status != 200) throw SourceHttpException(status)
            val mime = connection.getHeaderField("Content-Type")?.substringBefore(';')?.trim()
            if (!mime.equals("image/png", ignoreCase = true)) throw IOException("Expected normalized source PNG")
            val encoding = connection.getHeaderField("Content-Encoding")
            if (encoding != null && !encoding.trim().equals("identity", ignoreCase = true)) throw IOException("Encoded source response rejected")
            val declared = connection.getHeaderField("Content-Length")?.let {
                val length = it.toLongOrNull() ?: throw IOException("Invalid source response length")
                SourceLimits.requireLength(length)
                if (length > maxBytes) throw IOException("Source response exceeds available client budget")
                length
            }
            current(status)
            val result = SourceBytes.readAndClose(connection.inputStream, maxBytes) { current(status) }
            try {
                current(status)
                if (declared != null && result.size.toLong() != declared) throw IOException("Truncated source response")
                return result
            } catch (failure: Exception) { result.fill(0); throw failure }
        } finally { cancellation.detach(connection); connection.disconnect() }
    }
}
