package vn.edu.docintel.android.review

import java.io.IOException
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient

class AndroidReviewGateway(
    endpoint: BackendEndpoint,
    client: SessionClient,
    lease: SessionClient.Lease,
    private val original: ReviewTarget,
) : ReviewGateway {
    private val http = ReviewHttp(endpoint, client, lease)
    private val path = "/api/v1/documents/${original.documentId}"
    override fun verify() = http.verify()
    private fun validate(snapshot: ReviewSnapshot): ReviewSnapshot {
        checkWire(snapshot.target.documentId == original.documentId && snapshot.target.inputSha256 == original.inputSha256 && snapshot.target.documentType == original.documentType)
        verify(); return snapshot
    }
    private suspend fun bytes(method: String, uri: URI, body: ByteArray = byteArrayOf()): ByteArray {
        verify()
        val cancellation = CallCancellation()
        return try { ReviewIo.run(cancel = cancellation::cancel, dispose = { it.fill(0) }) { http.exchange(method, uri, body, cancellation) } }
        finally { body.fill(0) }
    }
    private suspend fun detail(method: String, uri: URI, body: ByteArray = byteArrayOf()): ReviewSnapshot {
        val raw = bytes(method, uri, body)
        return try { validate(ReviewJson.snapshot(raw)) } finally { raw.fill(0) }
    }
    override suspend fun load() = detail("GET", http.uri(path))
    override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot {
        validate(base)
        val saved = detail("PUT", http.uri("$path/review"), ReviewRequests.save(base, changed))
        if (saved.target != base.target || saved.revision != base.revision + 1 || changed.any { saved.decisions[it.key] != it.value }) {
            throw IOException("Save acknowledgement requires comparison")
        }
        return saved
    }
    override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot {
        validate(base); checkWire(base.valid && !base.confirmed)
        val confirmed = detail("POST", http.uri("$path/confirm"), ReviewRequests.revision(base))
        checkWire(confirmed.target == base.target && confirmed.revision == base.revision && confirmed.confirmed && confirmed.effective == base.effective)
        return confirmed
    }
    override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>,
        edits: vn.edu.docintel.android.invoice.InvoiceEdits?): ReviewSnapshot {
        validate(base)
        val saved = detail("PUT", http.uri("$path/review"), InvoiceReviewRequests.save(base, changed, edits))
        InvoiceReviewAcknowledgement.saved(base, changed, edits, saved)
        verify()
        return saved
    }
    override suspend fun confirmInvoice(base: ReviewSnapshot): ReviewSnapshot {
        validate(base)
        val confirmed = detail("POST", http.uri("$path/confirm"), InvoiceReviewRequests.revision(base))
        InvoiceReviewAcknowledgement.confirmed(base, confirmed)
        verify()
        return confirmed
    }
    override suspend fun export(base: ReviewSnapshot): ByteArray {
        validate(base); checkWire(base.supportsLegacyActions && base.valid && base.confirmed)
        val current = load()
        // A refreshed v2 detail must not enter the five-field export protocol either.
        checkWire(current.supportsLegacyActions)
        if (current.target != base.target || current.revision != base.revision || current.status != base.status || current.effective != base.effective) throw ReviewHttpException(409)
        val uri = URI.create(http.uri("$path/export").toASCIIString() + "?run_id=${base.target.runId}&revision=${base.revision}")
        val raw = bytes("GET", uri)
        try { ReviewJson.export(raw, base); verify(); return raw }
        catch (failure: Exception) { raw.fill(0); throw failure }
    }
}
