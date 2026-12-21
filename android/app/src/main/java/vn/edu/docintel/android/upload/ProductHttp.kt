package vn.edu.docintel.android.upload

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.selection.ImageRules

/** Raw product transport, separately bounded from the 64KiB session transport. */
class ProductHttp(
    private val endpoint: BackendEndpoint,
    private val session: SessionClient,
    private val open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection },
    private val timeoutMillis: Int = 15_000,
) {
    init { require(timeoutMillis in 1..30_000) }

    fun upload(operation: UploadOperation, bytes: ByteArray, cancellation: CallCancellation): ProductDocument {
        require(bytes.size.toLong() == operation.image.sizeBytes && bytes.size <= ImageRules.MAX_BYTES)
        operation.requireConsent()
        val parameters = linkedMapOf(
            "document_type" to operation.documentType, "data_origin" to operation.dataOrigin,
            "filename" to if (operation.image.mimeType == "image/png") "document.png" else "document.jpg",
        )
        if (operation.provider == vn.edu.docintel.android.session.RecognitionProvider.GOOGLE) {
            parameters["provider"] = "gemini"; parameters["send_to_google"] = "true"
        }
        val query = parameters.entries.joinToString("&") { encode(it.key) + "=" + encode(it.value) }
        val uri = URI.create(endpoint.api("/api/v1/documents").toASCIIString() + "?" + query)
        return exchange(operation.lease, "POST", uri, bytes, mapOf(
            "Content-Type" to operation.image.mimeType, "Idempotency-Key" to operation.key,
        ), cancellation, 202, operation::requireConsent).also { operation.verify(it) }
    }

    fun document(lease: SessionClient.Lease, id: String, cancellation: CallCancellation): ProductDocument {
        require(Regex("[0-9a-f]{32}").matches(id))
        return exchange(lease, "GET", endpoint.api("/api/v1/documents/$id"), byteArrayOf(), emptyMap(), cancellation, 200)
    }

    private fun exchange(
        lease: SessionClient.Lease, method: String, uri: URI, bytes: ByteArray,
        extraHeaders: Map<String, String>, cancellation: CallCancellation, expected: Int,
        beforeSend: () -> Unit = {},
    ): ProductDocument {
        beforeSend()
        session.verifyDestination(lease, uri)
        cancellation.check()
        val connection = open(uri)
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
        try {
            cancellation.attach(connection)
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            val headers = lease.headers().toMutableMap().apply {
                remove("Content-Type"); putAll(extraHeaders)
            }
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (method == "POST") {
                beforeSend()
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { stream ->
                    var offset = 0
                    while (offset < bytes.size) {
                        cancellation.check(); session.verify(lease, 0); beforeSend(); checkDeadline(deadline)
                        val count = minOf(8192, bytes.size - offset)
                        stream.write(bytes, offset, count); offset += count
                    }
                }
            }
            cancellation.check()
            val status = connection.responseCode
            session.verify(lease, status)
            if (status in 300..399) throw IOException("Product redirect rejected")
            if (status !in 200..599) throw IOException("Invalid product status")
            val declared = connection.getHeaderField("Content-Length")
            if (declared != null) {
                val size = declared.toLongOrNull() ?: throw IOException("Invalid product length")
                if (size !in 0..ProductJson.MAX_RESPONSE_BYTES.toLong()) throw IOException("Product response exceeds limit")
            }
            val body = (if (status >= 400) connection.errorStream else connection.inputStream)?.use {
                read(it, lease, cancellation, deadline)
            } ?: byteArrayOf()
            cancellation.check(); session.verify(lease, status); checkDeadline(deadline)
            if (status != expected) throw ProductStatusException(status)
            return ProductJson.decode(body)
        } finally {
            cancellation.detach(connection)
            connection.disconnect()
        }
    }

    private fun read(input: InputStream, lease: SessionClient.Lease, cancellation: CallCancellation, deadline: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            cancellation.check(); session.verify(lease, 0); checkDeadline(deadline)
            val count = input.read(buffer, 0, minOf(buffer.size, ProductJson.MAX_RESPONSE_BYTES + 1 - output.size()))
            if (count < 0) break
            if (count == 0) { val byte = input.read(); if (byte < 0) break; output.write(byte) }
            else output.write(buffer, 0, count)
            if (output.size() > ProductJson.MAX_RESPONSE_BYTES) throw IOException("Product response exceeds limit")
        }
        return output.toByteArray()
    }

    private fun checkDeadline(deadline: Long) {
        if (System.nanoTime() > deadline) throw InterruptedIOException("Product request deadline exceeded")
    }
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}

class ProductStatusException(val status: Int) : IOException("Product API status $status")
