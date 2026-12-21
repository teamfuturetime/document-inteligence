package vn.edu.docintel.android.invoice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.DocumentValue

/** Actual HTTP/auth/SQLite against the explicitly supplied disposable synthetic backend. */
@RunWith(AndroidJUnit4::class)
class InvoiceRevisionGatewayTest {
    @Test fun tableOnlySaveRoundtripAndConfirmationUsePersistedRevision() = runBlocking {
        val base = requireNotNull(InstrumentationRegistry.getArguments().getString("invoice224BaseUrl"))
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
        client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
        try {
            val lease = client.lease()
            val http = ReviewHttp(endpoint, client, lease)
            val raw = http.exchange("GET", http.uri("/api/v1/documents/" + "8".repeat(32)), byteArrayOf(), CallCancellation())
            val original = try { ReviewJson.snapshot(raw) } finally { raw.fill(0) }
            val gateway = AndroidReviewGateway(endpoint, client, lease, original.target)
            // Other independent tests intentionally persist zero rows or invalid raw values.
            // Prepare this case's explicit table instead of depending on execution order.
            var edits = InvoiceEdits(emptyMap(), original.invoice!!.rows.map { InvoiceEditedRow(it.rowId, emptyMap()) })
            if (edits.rows.isEmpty()) edits = InvoiceDraft.add(edits)
            val row = edits.rows.first().rowId
            edits = InvoiceDraft.change(edits, InvoiceAddress("buyer_name"), InvoiceEdit("Synthetic 001"))
            edits = InvoiceDraft.change(edits, InvoiceAddress("quantity", row), InvoiceEdit("1.5"))
            edits = InvoiceDraft.change(edits, InvoiceAddress("product_code", row), InvoiceEdit("001"))
            fun stats() = JSONObject(java.net.URL(base + "/__library/stats").readText())
            val before = stats()
            val saved = gateway.saveInvoice(original, emptyMap(), edits)
            assertEquals(original.revision + 1, saved.revision)
            assertEquals("draft", saved.status)
            assertEquals(edits, saved.invoice!!.edits)
            assertEquals(DocumentValue.Text("1.5"), saved.invoice!!.rows.first().values.getValue("quantity"))
            assertEquals(saved, gateway.load())
            assertTrue("Synthetic snapshot must be valid before confirmation", saved.valid)
            val confirmed = gateway.confirmInvoice(saved)
            assertEquals(saved.revision, confirmed.revision)
            assertTrue(confirmed.confirmed)
            assertEquals(saved.invoice!!.edits, confirmed.invoice!!.edits)
            val after = stats()
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("document_writes") + 2, after.getInt("document_writes"))
            val exports = JSONObject(java.net.URL(base + "/__invoice219/stats").readText())
            // Saving/confirming must not export automatically. Explicit export is
            // covered by NativeInvoiceExportBoundaryTest under #225.
            val afterExport = JSONObject(java.net.URL(base + "/__invoice219/stats").readText())
            assertEquals(exports.getInt("export_gets"), afterExport.getInt("export_gets"))
        } finally { client.logout(CallCancellation()) }
    }
}
