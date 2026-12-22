package vn.edu.docintel.android.session

import androidx.test.platform.app.InstrumentationRegistry
import java.net.URI
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.*
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Real TCP/auth/SQLite; controlled operational fixture, never Paddle or other inference. */
class NativeConnectionDiagnosticsTest {
    private fun base(unavailable: Boolean = false): String {
        val key = if (unavailable) "diagnosticsUnavailableBaseUrl" else "diagnosticsBaseUrl"
        return requireNotNull(InstrumentationRegistry.getArguments().getString(key)).also {
            require(URI(it).scheme == "http" && URI(it).host == "10.0.2.2")
        }
    }
    private fun stats(base: String) = URL(base + "/__library/stats").openConnection().run {
        connectTimeout = 5000; readTimeout = 5000
        getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }
    private fun unchanged(base: String, before: JSONObject) {
        val after = stats(base)
        for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
        assertFalse(after.getBoolean("ocr_executed"))
    }
    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main.immediate) { block() }
    private suspend fun idle(model: SessionViewModel) = withTimeout(10000) { while (main { model.state.busy }) delay(10) }
    @Test fun refreshUsesOnlyExistingOperationalAndSessionGetsWithoutDocumentWrites() = runBlocking<Unit> {
        val base = base(); val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val requests = CopyOnWriteArrayList<Pair<String, String>>()
        val wire = HttpUrlConnectionTransport(endpoint)
        val gateway = PlatformSessionGateway(endpoint, transport = ApiTransport { request, cancellation ->
            requests.add(request.method to request.path); wire.execute(request, cancellation)
        })
        val model = main { SessionViewModel({ gateway }, true) }
        try {
            main { model.configure(ConnectionSettings(base, "http://localhost:5173")) }; idle(model)
            main { model.login("alpha", "synthetic-passphrase-96".toCharArray()) }; idle(model)
            main { assertNull(model.state.diagnostics); assertNotNull(model.state.ownerId) }
            requests.clear(); val before = stats(base)
            repeat(2) {
                main { model.refresh(); assertNull(model.state.diagnostics) }; idle(model)
                main {
                    val value = requireNotNull(model.state.verifiedDiagnostics())
                    assertNotNull(value.backendVersion); assertEquals(DiagnosticProfile.PADDLEOCR, value.profile)
                    assertTrue(value.ready); assertTrue(value.ocrReady)
                    assertEquals(setOf(DiagnosticSchema.INVOICE_V1), value.schemas)
                    assertEquals(5_242_880L, value.maxUploadBytes)
                }
            }
            assertEquals(List(2) { listOf("GET" to "/api/v1/readiness", "GET" to "/api/v1/capabilities", "GET" to "/api/v1/auth/session") }.flatten(), requests.toList())
            unchanged(base, before)
            main { model.background(); assertNull(model.state.diagnostics) }
        } finally { main { model.logout() }; idle(model); main { model.disconnect() } }
    }
    @Test fun backendReplacementAndLogoutCannotReusePreviousVerifiedDiagnostics() = runBlocking<Unit> {
        val first = base(); val second = base(true)
        val beforeFirst = stats(first); val beforeSecond = stats(second)
        val model = main { SessionViewModel(debug = true) }
        try {
            main { model.configure(ConnectionSettings(first, "http://localhost:5173")) }; idle(model)
            main { assertTrue(requireNotNull(model.state.verifiedDiagnostics()).ready) }
            main { model.configure(ConnectionSettings(second, "http://localhost:5173")); assertNull(model.state.diagnostics) }; idle(model)
            main {
                val value = requireNotNull(model.state.verifiedDiagnostics())
                assertEquals(DiagnosticProfile.PADDLEOCR, value.profile)
                assertFalse(value.ready); assertFalse(value.ocrReady)
                model.logout(); assertNull(model.state.diagnostics)
            }; idle(model)
            main { assertNull(model.state.verifiedDiagnostics()) }
            unchanged(first, beforeFirst); unchanged(second, beforeSecond)
        } finally { main { model.disconnect() } }
    }
}
