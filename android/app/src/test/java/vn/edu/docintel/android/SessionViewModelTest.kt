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
        override suspend fun logout() { owner = null }
        override fun forget() { forgotten = true; owner = null }
    }

    @After fun resetDispatcher() = Dispatchers.resetMain()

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

    @Test fun oldLogoutCompletionCannotForgetNewLogin() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val fake = object : Fake() {
            override suspend fun logout() { withContext(NonCancellable) { release.await() } }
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
