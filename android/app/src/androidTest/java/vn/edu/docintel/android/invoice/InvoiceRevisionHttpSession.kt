package vn.edu.docintel.android.invoice

import androidx.test.platform.app.InstrumentationRegistry
import java.io.Closeable
import java.net.HttpURLConnection
import org.docintel.client.*
import org.json.JSONObject
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.DocumentValue

/** Explicit test-only session on the supplied disposable backend; no provider invocation. */
internal class InvoiceRevisionHttpSession(username: String = "alpha") : Closeable {
    private var closed = false
    val base = requireNotNull(InstrumentationRegistry.getArguments().getString("invoice224BaseUrl"))
    val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
    val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    init { require(java.net.URI(base).host == "10.0.2.2"); client.login(username, "synthetic-passphrase-96".toCharArray(), CallCancellation()) }
    val lease = client.lease()
    private val http = ReviewHttp(endpoint, client, lease)
    fun detail(): ReviewSnapshot {
        val bytes = http.exchange("GET", http.uri("/api/v1/documents/" + "8".repeat(32)), byteArrayOf(), CallCancellation())
        return try { ReviewJson.snapshot(bytes) } finally { bytes.fill(0) }
    }
    fun gateway(target: ReviewTarget) = AndroidReviewGateway(endpoint, client, lease, target)
    /** Explicit synthetic setup, before the test's request/SQLite baseline is captured. */
    suspend fun prepareDraft(prefix: String): ReviewSnapshot {
        val current = detail()
        val values = mapOf("invoice_number" to "$prefix-${current.revision}", "invoice_date" to "2026-12-21",
            "seller_name" to "Synthetic invoice revision", "total_amount" to "0", "currency" to "VND")
        return gateway(current.target).saveInvoice(current, values.mapValues { ReviewDecision(true, DocumentValue.Text(it.value)) },
            InvoiceEdits(emptyMap(), emptyList()))
    }
    fun stats(path: String = "/__library/stats"): JSONObject {
        val connection = java.net.URL(base + path).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 5000; connection.readTimeout = 5000
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }
    override fun close() {
        if (closed) return
        closed = true
        try { client.verify(lease, 0) } catch (_: SessionClient.StaleSessionException) { return }
        client.logout(CallCancellation())
    }
}
