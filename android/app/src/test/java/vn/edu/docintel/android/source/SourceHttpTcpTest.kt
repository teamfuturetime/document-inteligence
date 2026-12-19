package vn.edu.docintel.android.source

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Test

/** Host JVM TCP controls, not Android/backend or native OCR acceptance. */
class SourceHttpTcpTest {
    private val target = SourceTarget.fromProduct(sourceProduct())
    private fun exchange(response: ByteArray, action: (SourceHttp) -> Unit): String {
        val request = AtomicReference<String>()
        val failure = AtomicReference<Throwable>()
        val finished = CountDownLatch(1)
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5000
            val worker = Thread {
                try {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val raw = ByteArrayOutputStream()
                        while (raw.size() < 16_384) {
                            val b = socket.getInputStream().read()
                            if (b < 0) throw IOException("Missing request headers")
                            raw.write(b)
                            if (raw.toString(Charsets.US_ASCII).endsWith("\r\n\r\n")) break
                        }
                        request.set(raw.toString(Charsets.US_ASCII))
                        socket.getOutputStream().write(response); socket.getOutputStream().flush()
                    }
                } catch (error: Throwable) { failure.set(error) }
                finally { finished.countDown() }
            }
            worker.start()
            try {
                val endpoint = BackendEndpoint("http://127.0.0.1:${server.localPort}", "http://localhost:5173", true)
                val client = sourceClient(endpoint)
                action(SourceHttp(endpoint, client, client.lease(), timeoutMillis = 2000))
                assertTrue("Controlled server did not finish", finished.await(5, TimeUnit.SECONDS))
                failure.get()?.let { throw AssertionError("Controlled TCP server failed", it) }
            } finally { server.close(); worker.join(5000) }
        }
        return checkNotNull(request.get())
    }
    @Test fun actualHttpUrlConnectionAcceptsAChunkedPngResponseWithoutWrites() {
        val response = "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n3\r\nabc\r\n0\r\n\r\n".toByteArray()
        val request = exchange(response) { assertArrayEquals("abc".toByteArray(), it.image(target, CallCancellation())) }
        assertTrue(request.startsWith("GET /api/v1/documents/${target.review.documentId}/image HTTP/1.1\r\n"))
        assertTrue(request.contains("Cookie: docintel_session=synthetic", ignoreCase = true))
        assertFalse(request.contains("X-CSRF-Token", ignoreCase = true))
    }
    @Test fun realTcpTruncationAndRedirectRemainFailures() {
        val responses = listOf(
            "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: 4\r\nConnection: close\r\n\r\nabc",
            "HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:1/private\r\nContent-Length: 0\r\nConnection: close\r\n\r\n",
        )
        for (response in responses) exchange(response.toByteArray()) { http ->
            assertThrows(IOException::class.java) { http.image(target, CallCancellation()) }
        }
    }
}
