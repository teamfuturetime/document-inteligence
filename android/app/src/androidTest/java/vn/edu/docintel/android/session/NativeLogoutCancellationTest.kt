package vn.edu.docintel.android.session

import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.HttpUrlConnectionTransport
import org.junit.Assert.*
import org.junit.Test

/** R106-01: real Android TCP/auth/SQLite, with only the IO dispatch queue controlled. */
class NativeLogoutCancellationTest {
    @Test fun backgroundBeforeLogoutIoCannotReauthenticateOldOwner() = runBlocking {
        val base = InstrumentationRegistry.getArguments().getString("proofBaseUrl") ?: "http://10.0.2.2:18096"
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val platform = HttpUrlConnectionTransport(endpoint)
        val logoutRequests = AtomicInteger()
        val lastCookie = AtomicReference<String?>()
        val transport = ApiTransport { request, cancellation ->
            if (request.path.endsWith("/logout")) logoutRequests.incrementAndGet()
            if (request.path.endsWith("/session")) lastCookie.set(request.headers["Cookie"])
            platform.execute(request, cancellation)
        }
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
            val gateway = PlatformSessionGateway(endpoint, io, transport)
            val model = withContext(Dispatchers.Main) { SessionViewModel({ gateway }, true) }
            suspend fun settled() = withTimeout(15000) {
                while (withContext(Dispatchers.Main) { model.state.busy }) delay(10)
            }
            val release = CountDownLatch(1)
            try {
                withContext(Dispatchers.Main) { model.configure(ConnectionSettings(base, "http://localhost:5173")) }
                settled()
                withContext(Dispatchers.Main) { model.login("alpha", "synthetic-passphrase-96".toCharArray()) }
                settled()
                assertNotNull(withContext(Dispatchers.Main) { model.state.ownerId })
                withContext(Dispatchers.Main) { model.refresh() }; settled()
                assertNotNull(lastCookie.get())
                val occupied = CountDownLatch(1)
                io.executor.execute {
                    occupied.countDown()
                    check(release.await(15, TimeUnit.SECONDS)) { "Test did not release IO worker" }
                }
                assertTrue(occupied.await(5, TimeUnit.SECONDS))
                withContext(Dispatchers.Main) { model.logout(); model.background() }
                release.countDown()
                withContext(io) { /* drain the canceled logout dispatch */ }
                assertEquals(0, logoutRequests.get())
                withContext(Dispatchers.Main) { model.refresh() }; settled()
                val resumed = withContext(Dispatchers.Main) { model.state }
                assertTrue(resumed.verified)
                assertNull("Logout intent must clear the old owner before cancellable IO", resumed.ownerId)
                assertNull("Foreground refresh must not reuse the old cookie", lastCookie.get())
                assertEquals("Resume must not replay logout", 0, logoutRequests.get())
            } finally {
                release.countDown()
                withContext(Dispatchers.Main) { model.disconnect() }
            }
        }
    }
}
