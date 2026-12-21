package vn.edu.docintel.android

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.docintel.client.SessionCodec
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.*

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {
    private open class Fake : SessionGateway {
        var forgotten = false
        var owner: String? = null
        override suspend fun probe() = BackendStatus(false, false, "session")
        override suspend fun refresh() = SessionCodec.State("session", owner, owner?.let { "c".repeat(43) })
        override suspend fun login(username: String, password: CharArray): SessionCodec.State {
            owner = "a".repeat(32); password.fill('\u0000'); return refresh()
        }
        var logoutSends = 0
        var logoutCloses = 0
        override fun prepareLogout(): LogoutDelivery {
            owner = null
            return object : LogoutDelivery {
                override suspend fun send() { logoutSends++ }
                override fun close() { logoutCloses++ }
            }
        }
        override fun forget() { forgotten = true; owner = null }
    }

    @Test fun unauthorizedRefreshRetiresDraftOwnerBeforeSameAccountReturns() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var unauthorized = false
        val fake = object : Fake() {
            override suspend fun probe() = BackendStatus(true, false, "session",
                supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "gemini-example", googleMetadataComplete = true)
            override suspend fun refresh(): SessionCodec.State {
                if (unauthorized) throw org.docintel.client.SessionClient.StatusException::class.java
                    .getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }.newInstance(401)
                return super.refresh()
            }
        }
        fake.owner = "a".repeat(32)
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        assertTrue(model.state.providersFor("hoa_don").google)
        val bound = model.ownerRevision
        unauthorized = true
        model.refresh(); advanceUntilIdle()
        assertEquals(SessionIssue.UNAUTHORIZED, model.state.issue)
        assertNull(model.state.ownerId)
        assertFalse(model.state.providersFor("hoa_don").google)
        assertTrue(model.ownerRevision > bound)
        val retired = model.ownerRevision
        unauthorized = false
        model.refresh(); advanceUntilIdle()
        assertEquals(fake.owner, model.state.ownerId)
        assertTrue(model.ownerRevision > retired)
    }

    @After fun resetDispatcher() = Dispatchers.resetMain()

    @Test fun googleOnlyCapabilitiesRequireLiveOwnershipAndAreClearedOnBackendChange() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val google = BackendStatus(true, false, "session", providerMode = "unconfigured",
            supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "gemini-example", googleMetadataComplete = true)
        val first = object : Fake() { override suspend fun probe() = google }
        first.owner = "a".repeat(32)
        val second = object : Fake() { override suspend fun probe(): BackendStatus = throw IOException("offline") }
        var connects = 0
        val model = SessionViewModel({ if (connects++ == 0) first else second }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        assertEquals(ProviderReadiness(google = true), model.state.providersFor("hoa_don"))
        model.background()
        assertEquals(ProviderReadiness(), model.state.providersFor("hoa_don"))
        model.refresh(); advanceUntilIdle()
        assertTrue(model.state.providersFor("hoa_don").google)
        model.configure(ConnectionSettings("http://127.0.0.1:18098", "http://localhost:5173"))
        assertNull(model.state.backend)
        assertEquals(ProviderReadiness(), model.state.providersFor("hoa_don"))
        advanceUntilIdle()
        assertEquals(SessionIssue.CONNECTION, model.state.issue)
        assertNull(model.state.backend)
        assertEquals(ProviderReadiness(), model.state.providersFor("hoa_don"))
        model.configure(ConnectionSettings("", ""))
        assertEquals(SessionIssue.CONFIGURATION, model.state.issue)
        assertEquals(ProviderReadiness(), model.state.providersFor("hoa_don"))
    }

    @Test fun lateOldProbeCannotRestoreGoogleAfterSwitchingToALocalBackend() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val first = object : Fake() {
            override suspend fun probe() = withContext(NonCancellable) {
                release.await()
                BackendStatus(true, false, "session", supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "gemini-old",
                    googleMetadataComplete = true)
            }
        }
        val local = BackendStatus(true, true, "session", providerMode = "tesseract",
            supportedSchemas = setOf("hoa_don@1.0.0"),
            features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
        val second = object : Fake() { override suspend fun probe() = local }
        second.owner = "b".repeat(32)
        var connects = 0
        val model = SessionViewModel({ if (connects++ == 0) first else second }, true)
        model.configure(ConnectionSettings.defaults(true)); runCurrent()
        model.configure(ConnectionSettings("http://127.0.0.1:18098", "http://localhost:5173")); runCurrent()
        assertEquals(ProviderReadiness(local = true), model.state.providersFor("hoa_don"))
        release.complete(Unit); advanceUntilIdle()
        assertEquals(local, model.state.backend)
        assertEquals(second.owner, model.state.ownerId)
        assertFalse(model.state.providersFor("hoa_don").google)
    }

    @Test fun loginLogoutAndExplicitDisconnectKeepNoPasswordInState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake(); val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        assertTrue(model.state.verified); assertNull(model.state.ownerId)
        val password = "synthetic-passphrase".toCharArray()
        model.login("alpha", password); assertTrue(password.all { it == '\u0000' }); advanceUntilIdle()
        assertEquals("a".repeat(32), model.state.ownerId)
        model.logout(); advanceUntilIdle(); assertNull(model.state.ownerId)
        model.disconnect(); assertFalse(model.state.configured); assertTrue(fake.forgotten)
    }

    @Test fun cancelledUncooperativeCompletionCannotRestoreOwnership() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val fake = object : Fake() {
            override suspend fun refresh(): SessionCodec.State = withContext(NonCancellable) {
                gate.await()
                done.complete(Unit)
                SessionCodec.State("session", "a".repeat(32), "c".repeat(43))
            }
        }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); runCurrent()
        model.cancel(); gate.complete(Unit); advanceUntilIdle(); done.await()
        assertNull(model.state.ownerId); assertFalse(model.state.verified)
    }

    @Test fun invalidReleaseEndpointNeverCreatesNetworkClient() {
        var created = false
        val model = SessionViewModel({ created = true; Fake() }, false)
        model.configure(ConnectionSettings.defaults(true))
        assertFalse(created); assertEquals(SessionIssue.CONFIGURATION, model.state.issue)
    }

    @Test fun failedRevalidationHidesPreviousOwnerAndDoesNotRetryWrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var reads = 0
        val fake = object : Fake() {
            override suspend fun refresh(): SessionCodec.State {
                if (++reads > 1) throw IOException("synthetic offline")
                return SessionCodec.State("session", "a".repeat(32), "c".repeat(43))
            }
        }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle(); assertNotNull(model.state.ownerId)
        model.refresh(); assertNull(model.state.ownerId); advanceUntilIdle()
        assertEquals(SessionIssue.CONNECTION, model.state.issue); assertEquals(2, reads)
    }

    @Test fun backgroundHidesOwnerAndResumeRevalidatesWithoutAWrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake().apply { owner = "a".repeat(32) }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        // configure deliberately forgets only a previously installed gateway.
        assertNotNull(model.state.ownerId)
        model.background(); assertNull(model.state.ownerId); assertFalse(model.state.verified)
        assertFalse(fake.forgotten)
        model.refresh(); advanceUntilIdle(); assertNotNull(model.state.ownerId)
    }

    @Test fun logoutClearsBeforeMainLaunchAndCanceledLaunchDropsRequest() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake().apply { owner = "a".repeat(32) }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        model.logout()
        assertNull("Local owner cleared synchronously, before main launch", fake.owner)
        model.background(); advanceUntilIdle()
        assertEquals(0, fake.logoutSends)
        assertTrue("Canceled-before-start delivery must release its snapshot", fake.logoutCloses > 0)
        model.refresh(); advanceUntilIdle()
        assertTrue(model.state.verified); assertNull(model.state.ownerId)
        assertEquals("Resume must not replay logout", 0, fake.logoutSends)
    }

    @Test fun oldLogoutCompletionCannotForgetNewLogin() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val fake = object : Fake() {
            override fun prepareLogout(): LogoutDelivery {
                owner = null
                return object : LogoutDelivery {
                    override suspend fun send() { withContext(NonCancellable) { release.await() } }
                    override fun close() { }
                }
            }
        }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        model.logout(); runCurrent()
        model.login("alpha", "synthetic-passphrase".toCharArray()); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertEquals("a".repeat(32), model.state.ownerId); assertFalse(fake.forgotten)
    }

    @Test fun readOnlyRevalidationKeepsOwnerBindingButLogoutInvalidatesIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake().apply { owner = "a".repeat(32) }
        val model = SessionViewModel({ fake }, true)
        model.configure(ConnectionSettings.defaults(true)); advanceUntilIdle()
        val revision = model.ownerRevision
        model.background(); model.refresh(); advanceUntilIdle()
        assertEquals(revision, model.ownerRevision)
        model.logout(); assertTrue(model.ownerRevision > revision); advanceUntilIdle()
    }
}
