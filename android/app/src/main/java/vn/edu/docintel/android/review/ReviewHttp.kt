package vn.edu.docintel.android.review

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient

/** One exchange, no redirects or application retries; PUT/POST use fixed-length streaming. */
class ReviewHttp(
    private val endpoint: BackendEndpoint,
    private val client: SessionClient,
    private val lease: SessionClient.Lease,
    private val open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection },
    private val timeoutMillis: Int = 15_000,
) {
    init { require(timeoutMillis in 1..30_000) }
    fun verify() = client.verify(lease, 0)
    fun uri(path: String): URI = endpoint.api(path)
    fun exchange(method: String, uri: URI, body: ByteArray, cancellation: CallCancellation, expectedStatus: Int = 200): ByteArray {
        require(expectedStatus == 200 || (expectedStatus == 202 && method == "POST"))
        require(method in setOf("GET", "PUT", "POST") && body.size <= ReviewRequests.MAX_BYTES && (method != "GET" || body.isEmpty()))
        client.verifyDestination(lease, uri); cancellation.check()
        val connection = open(uri)
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
        fun current(status: Int = 0) {
            cancellation.check(); client.verify(lease, status)
            if (System.nanoTime() > deadline) throw InterruptedIOException("Review request deadline exceeded")
        }
        try {
            cancellation.attach(connection)
            connection.requestMethod = method; connection.instanceFollowRedirects = false; connection.useCaches = false
            connection.connectTimeout = timeoutMillis; connection.readTimeout = timeoutMillis
            lease.headers().filterKeys { method != "GET" || it.lowercase() !in setOf("content-type", "origin", "x-csrf-token", "x-requested-with") }
                .forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.setRequestProperty("Accept", "application/json")
            if (method != "GET") {
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true; connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { output -> current(); output.write(body); current() }
            }
            current()
            val status = connection.responseCode; current(status)
            if (status in 300..399) throw IOException("Review redirect rejected")
            val declared = connection.getHeaderField("Content-Length")
            if (declared != null) {
                val size = declared.toLongOrNull() ?: throw IOException("Invalid review response size")
                if (size !in 0..ReviewJson.MAX_RESPONSE_BYTES.toLong()) throw IOException("Review response exceeds limit")
            }
            val result = (if (status >= 400) connection.errorStream else connection.inputStream)?.use { read(it) { current(status) } } ?: byteArrayOf()
            current(status)
            if (status != expectedStatus) { result.fill(0); throw ReviewHttpException(status) }
            if (connection.getHeaderField("Content-Type")?.substringBefore(';')?.trim()?.lowercase() != "application/json") {
                result.fill(0); throw IOException("Expected review JSON response")
            }
            return result
        } finally { cancellation.detach(connection); connection.disconnect() }
    }
    private fun read(input: InputStream, verify: () -> Unit): ByteArray {
        val result = ByteArrayOutputStream(); val buffer = ByteArray(8192)
        while (true) {
            verify()
            val count = input.read(buffer, 0, minOf(buffer.size, ReviewJson.MAX_RESPONSE_BYTES + 1 - result.size()))
            if (count < 0) break
            if (count == 0) { val single = input.read(); if (single < 0) break; result.write(single) } else result.write(buffer, 0, count)
            if (result.size() > ReviewJson.MAX_RESPONSE_BYTES) throw IOException("Review response exceeds limit")
        }
        return result.toByteArray()
    }
}
