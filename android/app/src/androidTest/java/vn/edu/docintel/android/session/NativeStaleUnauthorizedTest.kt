package vn.edu.docintel.android.session

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.upload.ProductHttp

/** Delay an actual revoked-session 401 after TCP receipt; do not synthesize its status. */
class NativeStaleUnauthorizedTest {
    @get:Rule val bounded = Timeout.seconds(90)

    @Test fun delayedRealUnauthorizedResponseCannotClearNewOwner() {
        val endpoint = BackendEndpoint("http://10.0.2.2:18096", "http://localhost:5173", true)
        val received = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
        try {
            client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            val ownerA = client.ownerId()
            val oldLease = client.lease()
            val control = URL("http://10.0.2.2:18096/__proof/revoke/alpha").openConnection() as HttpURLConnection
            try {
                control.requestMethod = "POST"
                control.connectTimeout = 5000; control.readTimeout = 5000
                assertEquals(200, control.responseCode)
                control.inputStream.use { it.readBytes() }
            } finally { control.disconnect() }
            val http = ProductHttp(endpoint, client, { uri ->
                val native = uri.toURL().openConnection() as HttpURLConnection
                native.connectTimeout = 5000; native.readTimeout = 5000
                native.instanceFollowRedirects = false
                object : HttpURLConnection(uri.toURL()) {
                    override fun connect() = native.connect()
                    override fun disconnect() = native.disconnect()
                    override fun usingProxy() = native.usingProxy()
                    override fun setRequestMethod(method: String) { native.requestMethod = method }
                    override fun setRequestProperty(name: String, value: String) = native.setRequestProperty(name, value)
                    override fun getInputStream() = native.inputStream
                    override fun getErrorStream() = native.errorStream
                    override fun getResponseCode(): Int {
                        val status = native.responseCode
                        assertEquals(401, status)
                        received.countDown()
                        check(release.await(30, TimeUnit.SECONDS)) { "Late response gate was not released" }
                        return status
                    }
                }
            })
            val old = executor.submit<Boolean> {
                try { http.document(oldLease, "a".repeat(32), CallCancellation()); false }
                catch (_: SessionClient.StaleSessionException) { true }
            }
            assertTrue("Real A 401 must be received before logging B in", received.await(15, TimeUnit.SECONDS))
            val ownerB = client.login("beta", "synthetic-passphrase-96".toCharArray(), CallCancellation()).userId
            assertNotEquals(ownerA, ownerB)
            release.countDown()
            assertTrue(old.get(15, TimeUnit.SECONDS))
            assertEquals(ownerB, client.ownerId())
            assertEquals(ownerB, client.refresh(CallCancellation()).userId)
        } finally {
            release.countDown()
            executor.shutdownNow()
            try { assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS)) }
            finally { client.logout(CallCancellation()) }
        }
    }
}
