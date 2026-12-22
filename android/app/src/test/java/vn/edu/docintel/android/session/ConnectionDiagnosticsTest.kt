package vn.edu.docintel.android.session

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.docintel.client.SessionCodec
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionDiagnosticsTest {
    @After fun reset() = Dispatchers.resetMain()
    private val endpoint = ConnectionSettings.defaults(true)
    private val paddle = BackendStatus(true, true, "session", providerMode = "paddleocr", appVersion = "0.12.0",
        supportedSchemas = setOf("hoa_don@1.0.0"))
    private open class Gateway(var value: BackendStatus) : SessionGateway {
        var reads = 0
        override suspend fun probe(): BackendStatus { reads++; return value }
        override suspend fun refresh() = SessionCodec.State("session", "a".repeat(32), "c".repeat(43))
        override suspend fun login(username: String, password: CharArray) = refresh().also { password.fill('\u0000') }
        override fun prepareLogout() = object : LogoutDelivery {
            override suspend fun send() { }
            override fun close() { }
        }
        override fun forget() { }
    }
    private fun TestScope.model(gateway: Gateway): SessionViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return SessionViewModel({ gateway }, true).also { it.configure(endpoint); advanceUntilIdle(); assertNull(it.state.issue) }
    }
    @Test fun projectionUsesOnlyBoundedKnownOperationalValues() {
        val source = paddle.copy(appVersion = "private-token://cookie", providerMode = "private-owner",
            maxUploadBytes = -1, supportedSchemas = setOf("hoa_don@2.0.0", "private-document-name"),
            uploadMediaTypes = setOf("image/png", "content://private-file"), geminiModel = "private-password",
            geminiError = "private-exception", features = mapOf("private-csrf" to "private-cookie"))
        val value = ConnectionDiagnostics.from(source)
        assertNull(value.backendVersion); assertEquals(DiagnosticProfile.UNKNOWN, value.profile)
        assertEquals(setOf(DiagnosticSchema.INVOICE_V2, DiagnosticSchema.UNKNOWN), value.schemas)
        assertEquals(setOf(DiagnosticMedia.PNG, DiagnosticMedia.UNKNOWN), value.media)
        assertNull(value.maxUploadBytes); assertFalse(value.toString().contains("private"))
        assertThrows(UnsupportedOperationException::class.java) { (value.schemas as MutableSet).clear() }
    }
    @Test fun refreshPublishesCurrentMetadataAndExplicitReadiness() = runTest {
        val gateway = Gateway(paddle.copy(ready = false, ocrReady = false)); val model = model(gateway)
        val value = requireNotNull(model.state.verifiedDiagnostics())
        assertEquals("0.12.0", value.backendVersion); assertEquals(DiagnosticProfile.PADDLEOCR, value.profile)
        assertFalse(value.ready); assertFalse(value.ocrReady); assertEquals(5_242_880L, value.maxUploadBytes)
        model.refresh(); assertNull(model.state.verifiedDiagnostics()); advanceUntilIdle()
        assertNotNull(model.state.verifiedDiagnostics()); assertEquals(2, gateway.reads)
    }
    @Test fun logoutLoginCancelBackgroundAndDisconnectWithdrawMetadataSynchronously() = runTest {
        val gateway = Gateway(paddle); val model = model(gateway)
        assertNotNull(model.state.verifiedDiagnostics())
        model.logout(); assertNull(model.state.diagnostics); advanceUntilIdle(); assertNull(model.state.verifiedDiagnostics())
        model.refresh(); advanceUntilIdle(); assertNotNull(model.state.verifiedDiagnostics())
        model.login("private-user", "private-password".toCharArray()); assertNull(model.state.diagnostics)
        advanceUntilIdle(); assertNull(model.state.verifiedDiagnostics())
        model.refresh(); advanceUntilIdle(); model.background(); assertNull(model.state.diagnostics)
        model.refresh(); advanceUntilIdle(); model.cancel(); assertNull(model.state.diagnostics)
        model.refresh(); advanceUntilIdle(); model.disconnect(); assertNull(model.state.diagnostics)
    }
    @Test fun failedRefreshDoesNotExposePreviousSnapshotOrException() = runTest {
        var fail = false
        val gateway = object : Gateway(paddle) {
            override suspend fun probe(): BackendStatus { if (fail) throw IOException("private-cookie private-file"); return super.probe() }
        }
        val model = model(gateway); assertNotNull(model.state.verifiedDiagnostics())
        fail = true; model.refresh(); advanceUntilIdle()
        assertNull(model.state.diagnostics); assertEquals(SessionIssue.CONNECTION, model.state.issue)
    }
    @Test fun lateOldBackendCannotPublishAfterConfigurationSwitch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val old = object : Gateway(paddle.copy(appVersion = "1.0.0")) {
            override suspend fun probe() = withContext(NonCancellable) { gate.await(); value }
        }
        val current = Gateway(paddle.copy(appVersion = "2.0.0")); var opens = 0
        val model = SessionViewModel({ if (opens++ == 0) old else current }, true)
        model.configure(endpoint); runCurrent()
        model.configure(ConnectionSettings("http://127.0.0.1:18098", "http://localhost:5173")); runCurrent()
        assertEquals("2.0.0", model.state.verifiedDiagnostics()?.backendVersion)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals("2.0.0", model.state.verifiedDiagnostics()?.backendVersion)
    }
    @Test fun unavailablePartialAndUnverifiedStatesNeverInventValues() {
        assertNull(SessionUiState().verifiedDiagnostics())
        val value = ConnectionDiagnostics.from(paddle.copy(appVersion = null, supportedSchemas = emptySet(), uploadMediaTypes = emptySet()))
        assertNull(value.backendVersion); assertTrue(value.schemas.isEmpty()); assertTrue(value.media.isEmpty())
        val state = SessionUiState(configured = true, verified = true, diagnostics = value)
        assertSame(value, state.verifiedDiagnostics()); assertNull(state.copy(verified = false).verifiedDiagnostics())
        assertNull(state.copy(busy = true).verifiedDiagnostics()); assertNull(state.copy(configured = false).verifiedDiagnostics())
    }
    @Test fun backendVersionIsBoundedAndNeverAnArbitrarySupportTextField() {
        assertEquals("0.12.0", diagnosticVersion("0.12.0"))
        for (raw in listOf(null, "", "cookie=private", "content://private", "1.2.3-token", "a".repeat(32), "1.2.3\n", "12345.2.3")) {
            assertNull(diagnosticVersion(raw))
        }
    }

    @Test fun lateProbeFromPreviousSessionCannotRestoreMetadataAfterLogout() = runTest {
        val release = CompletableDeferred<Unit>(); var hold = false
        val gateway = object : Gateway(paddle) {
            override suspend fun probe(): BackendStatus = if (hold) withContext(NonCancellable) { release.await(); value } else super.probe()
        }
        val model = model(gateway); assertNotNull(model.state.verifiedDiagnostics())
        hold = true; model.refresh(); runCurrent()
        model.logout(); runCurrent()
        assertTrue(model.state.verified); assertNull(model.state.diagnostics)
        release.complete(Unit); advanceUntilIdle()
        assertNull(model.state.diagnostics); assertNull(model.state.ownerId)
    }

}
