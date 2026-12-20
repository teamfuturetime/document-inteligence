package vn.edu.docintel.android.session

import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Requires the disposable loopback backend fixture; real Android TCP, auth and SQLite. */
class NativeSessionProofTest {
    private val base = InstrumentationRegistry.getArguments().getString("proofBaseUrl") ?: "http://10.0.2.2:18096"
    private val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
    private val transport = HttpUrlConnectionTransport(endpoint)
    private var lastHeaders: Map<String, String> = emptyMap()
    private var lastJson = JSONObject()
    private val recording = ApiTransport { request, cancellation ->
        lastHeaders = request.headers
        transport.execute(request, cancellation).also {
            if (it.body().isNotEmpty()) lastJson = JSONObject(String(it.body(), Charsets.UTF_8))
        }
    }
    private val client = SessionClient(endpoint, recording, SessionJson())
    private fun login(name: String = "alpha") = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())
    private fun refresh() = client.refresh(CallCancellation())
    private fun request(path: String, method: String = "GET", cookie: String? = null, csrf: String? = null, body: String = "", origin: String = "http://localhost:5173"): ApiTransport.Response {
        val headers = mutableMapOf("Accept" to "application/json")
        if (cookie != null) headers["Cookie"] = cookie
        if (csrf != null) headers["X-CSRF-Token"] = csrf
        if (method == "POST") { headers["Content-Type"] = "application/json"; headers["Origin"] = origin }
        val request = ApiTransport.Request(method, path, headers, body.toByteArray())
        try { return transport.execute(request, CallCancellation()) } finally { request.discard() }
    }
    private fun control(action: String) {
        val connection = URL("$base/__proof/$action/alpha").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"; connection.connectTimeout = 5000; connection.readTimeout = 5000
            assertEquals(200, connection.responseCode)
            connection.inputStream.use { it.readBytes() }
        } finally { connection.disconnect() }
    }

    @Test fun operationalReadinessRetainsCapabilitiesAndAuthenticatedCookieRoundtrip() {
        val status = BackendProbe(transport).read(CallCancellation())
        assertFalse(status.ready)
        assertFalse(status.ocrReady)
        assertEquals("session", status.authMode)
        assertEquals("unconfigured", status.providerMode)
        assertEquals(setOf("hoa_don@1.0.0", "don_de_nghi@1.0.0"), status.supportedSchemas)
        assertEquals("implemented", status.features["persistence"])
        assertNull(status.geminiModel)
        assertEquals("GEMINI_DISABLED", status.geminiError)
        assertEquals(ProviderReadiness(), status.providersFor("hoa_don"))
        assertNull(refresh().userId)
        assertNotNull(login().userId)
        assertEquals(client.ownerId(), refresh().userId)
        assertTrue(lastHeaders["Cookie"].orEmpty().contains("docintel_session="))
        client.logout(CallCancellation())
        assertNull(refresh().userId)
    }

    @Test fun csrfAndOriginFailuresDoNotSilentlyLogOutTheUser() {
        login(); refresh()
        val cookie = lastHeaders["Cookie"]!!
        val csrf = lastJson.getString("csrf_token")
        assertEquals(403, request("/api/v1/auth/logout", "POST", cookie).status)
        assertEquals(403, request("/api/v1/auth/logout", "POST", cookie, csrf, origin = "http://evil.example").status)
        assertEquals(403, request("/api/v1/auth/login", "POST", body = """{"username":"alpha","password":"synthetic-passphrase-96"}""").status)
        assertNotNull(refresh().userId)
        client.logout(CallCancellation())
    }

    @Test fun expiredSessionIsAnonymousAndCannotReadDocuments() {
        login(); refresh(); val cookie = lastHeaders["Cookie"]!!
        control("expire")
        assertNull(refresh().userId); assertNull(client.ownerId())
        assertEquals(401, request("/api/v1/documents", cookie = cookie).status)
    }

    @Test fun revokedSessionIsAnonymousAndCannotReadDocuments() {
        login(); refresh(); val cookie = lastHeaders["Cookie"]!!
        control("revoke")
        assertNull(refresh().userId); assertNull(client.ownerId())
        assertEquals(401, request("/api/v1/documents", cookie = cookie).status)
    }

    @Test fun switchingOwnerRevokesOldCookieAndRejectsForeignReadsAndWrites() {
        val alpha = login().userId
        refresh(); val oldCookie = lastHeaders["Cookie"]!!
        val beta = login("beta").userId
        assertNotEquals(alpha, beta)
        refresh()
        val cookie = lastHeaders["Cookie"]!!
        val csrf = lastJson.getString("csrf_token")
        assertEquals(401, request("/api/v1/documents", cookie = oldCookie).status)
        val own = JSONObject(String(request("/api/v1/documents", cookie = cookie).body())).getInt("total")
        assertEquals(1, own)
        assertEquals(200, request("/api/v1/documents/" + "b".repeat(32), cookie = cookie).status)
        val foreign = "/api/v1/documents/" + "a".repeat(32)
        assertEquals(404, request(foreign, cookie = cookie).status)
        assertEquals(404, request("$foreign/runs", "POST", cookie, csrf, """{"expected_run_id":"${"1".repeat(32)}"}""").status)
        client.logout(CallCancellation())
    }
}
