package vn.edu.docintel.android.source

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InterruptedIOException
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test

class SourceHttpRaceTest {
    private val target = SourceTarget.fromProduct(sourceProduct())
    @Test fun foreignEndpointCannotReceiveEvenTheFirstCookieHeader() {
        val client = sourceClient()
        val other = BackendEndpoint("http://127.0.0.1:9999", "http://localhost:5173", true)
        val http = SourceHttp(other, client, client.lease(), { throw AssertionError("Foreign open") })
        assertThrows(IOException::class.java) { http.image(target, CallCancellation()) }
    }
    @Test fun totalDeadlineIncludesHeadersAndBodyAndAlwaysDisconnects() {
        for (duringBody in listOf(false, true)) {
            val client = sourceClient(); var now = 0L
            val connection = object : SourceConnection() {
                override fun getResponseCode(): Int { if (!duringBody) now = 15_000_000_000L; return 200 }
                override fun getInputStream(): ByteArrayInputStream {
                    reads++
                    return object : ByteArrayInputStream(bytes) {
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            now = 15_000_000_000L
                            return super.read(b, off, len)
                        }
                        override fun close() { streamCloses++; super.close() }
                    }
                }
            }
            val http = SourceHttp(sourceEndpoint, client, client.lease(), { connection }, { now })
            assertThrows(InterruptedIOException::class.java) { http.image(target, CallCancellation()) }
            assertTrue(connection.disconnected)
            assertEquals(if (duringBody) 1 else 0, connection.streamCloses)
        }
    }
    @Test fun lateUnauthorizedResponseFromAnOldLeaseCannotInvalidateTheNewSession() {
        val client = sourceClient(); val old = client.lease()
        val connection = object : SourceConnection(401) {
            override fun getResponseCode(): Int {
                client.login("next", "synthetic-test-password".toCharArray(), CallCancellation())
                return 401
            }
        }
        val http = SourceHttp(sourceEndpoint, client, old, { connection })
        assertThrows(SessionClient.StaleSessionException::class.java) { http.image(target, CallCancellation()) }
        assertNotNull(client.ownerId()); client.verify(client.lease(), 0)
        assertTrue(connection.disconnected); assertEquals(0, connection.reads)
    }
    @Test fun cancellationDuringHeadersClosesTheActiveConnectionAndDoesNotReadBody() {
        val client = sourceClient(); val signal = CallCancellation()
        val connection = object : SourceConnection() {
            override fun getResponseCode(): Int { signal.cancel(); return 200 }
        }
        assertThrows(InterruptedIOException::class.java) {
            SourceHttp(sourceEndpoint, client, client.lease(), { connection }).image(target, signal)
        }
        assertTrue(connection.disconnected); assertEquals(0, connection.reads)
    }
}
