package vn.edu.docintel.android.session

import android.os.Looper
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.junit.Assert.*
import org.junit.Test

class SessionGatewayTest {
    private val endpoint = BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true)
    private val json = """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}"""

    @Test fun nativeCodecAndCookieJarRunOffMainAndErasePassword() = runBlocking {
        val gateway = PlatformSessionGateway(endpoint) { request, _ ->
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            if (request.path.endsWith("/logout")) {
                assertTrue(request.headers["Cookie"].orEmpty().contains("docintel_session=synthetic"))
                assertEquals("b".repeat(43), request.headers["X-CSRF-Token"])
                ApiTransport.Response(204, emptyMap(), byteArrayOf())
            } else ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1; HttpOnly")), json.toByteArray())
        }
        val password = "synthetic-passphrase".toCharArray()
        assertEquals("a".repeat(32), gateway.login("alpha", password).userId)
        assertTrue(password.all { it == '\u0000' })
        assertEquals("a".repeat(32), gateway.refresh().userId)
        // Main only captures/invalidate locally; actual logout transport remains off main.
        val pending = withContext(Dispatchers.Main) { gateway.prepareLogout() }
        try { pending.send() } finally { pending.close() }
        gateway.forget()
    }

    @Test fun coroutineCancellationReachesTheBlockingTransport() = runBlocking {
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val cancelled = AtomicBoolean()
        val gateway = PlatformSessionGateway(endpoint) { _, cancellation ->
            started.countDown()
            try {
                while (true) { cancellation.check(); Thread.sleep(5) }
                @Suppress("UNREACHABLE_CODE") ApiTransport.Response(200, emptyMap(), json.toByteArray())
            } catch (failure: IOException) {
                cancelled.set(true); throw failure
            } finally { stopped.countDown() }
        }
        val job = launch(Dispatchers.Default) { gateway.refresh() }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        withTimeout(5000) { job.cancelAndJoin() }
        assertTrue(stopped.await(5, TimeUnit.SECONDS))
        assertTrue(cancelled.get())
    }
}
