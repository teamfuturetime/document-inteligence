package vn.edu.docintel.android.invoice

import androidx.test.platform.app.InstrumentationRegistry
import java.io.Closeable
import java.net.URI
import java.net.URL
import java.net.HttpURLConnection
import org.docintel.client.*
import org.json.JSONObject
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.DocumentValue

/** Real HTTP/session/SQLite; only an explicit loopback synthetic fixture is accepted. */
internal class InvoiceExportHttpSession(username: String = "alpha") : Closeable {
    val base = requireNotNull(InstrumentationRegistry.getArguments().getString("invoiceExportBaseUrl"))
    init { require(URI(base).host == "10.0.2.2") }
    val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
    val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    init { client.login(username, "synthetic-passphrase-96".toCharArray(), CallCancellation()) }
    private val lease = client.lease()
    private val http = ReviewHttp(endpoint, client, lease)
    fun read(path: String): ByteArray = http.exchange("GET", http.uri(path), byteArrayOf(), CallCancellation())
    fun detail(documentId: String = "8".repeat(32)): ReviewSnapshot {
        val bytes = read("/api/v1/documents/$documentId")
        return try { ReviewJson.snapshot(bytes) } finally { bytes.fill(0) }
    }
    fun gateway(base: ReviewSnapshot) = AndroidReviewGateway(endpoint, client, lease, base.target)
    fun captured(base: ReviewSnapshot) = read("/api/v1/__export225/last/${base.target.documentId}")
    fun hold(action: String) {
        require(action in setOf("arm", "release"))
        http.exchange("POST", http.uri("/api/v1/__export225/hold/$action"), "{}".toByteArray(), CallCancellation()).fill(0)
    }
    fun held(): Boolean {
        val bytes = read("/api/v1/__export225/hold")
        return try { JSONObject(String(bytes, Charsets.UTF_8)).getBoolean("waiting") } finally { bytes.fill(0) }
    }
    fun expireSyntheticAlphaSessions() {
        val connection = URL(base + "/__proof/expire/alpha").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"; connection.connectTimeout = 5000; connection.readTimeout = 5000
            check(connection.responseCode == 200)
            connection.inputStream.close()
        } finally { connection.disconnect() }
    }
    fun stats(path: String = "/__library/stats"): JSONObject = URL(base + path).openConnection().run {
        connectTimeout = 5000; readTimeout = 5000
        getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }
    /** Explicit setup only, before no-write baselines; creates a unique revision/filename per test. */
    suspend fun prepareConfirmed(): ReviewSnapshot {
        val before = detail()
        val machine = requireNotNull(before.invoice).machine
        val edits = InvoiceEdits(mapOf("buyer_name" to InvoiceEdit("Bên mua đã lưu 🛒")),
            machine.rows.reversed().map { InvoiceEditedRow(it.rowId, emptyMap()) })
        val fields = mapOf("invoice_number" to "000225", "invoice_date" to "2026-12-21", "seller_name" to "Hóa đơn tổng hợp",
            "total_amount" to "0", "currency" to "VND").mapValues { ReviewDecision(true, DocumentValue.Text(it.value)) }
        val gateway = gateway(before)
        val saved = gateway.saveInvoice(before, fields, edits)
        return gateway.confirmInvoice(saved)
    }
    override fun close() {
        try { client.verify(lease, 0) } catch (_: SessionClient.StaleSessionException) { return }
        try { client.logout(CallCancellation()) }
        catch (expired: SessionClient.StatusException) { if (expired.status != 401) throw expired }
    }
}
