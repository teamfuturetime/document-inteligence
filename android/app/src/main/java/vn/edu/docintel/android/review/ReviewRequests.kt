package vn.edu.docintel.android.review

import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.review.ReviewWriteJson.value
import vn.edu.docintel.android.review.ReviewWriteJson.bounded
import vn.edu.docintel.android.review.ReviewWriteJson.quoted

/** Exact existing backend requests. No omission/null/zero conversion or auto-retry. */
object ReviewRequests {
    const val MAX_BYTES = 65_536
    fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ByteArray {
        require(base.supportsLegacyActions) { "This snapshot does not support legacy writes" }
        require(changed.isNotEmpty() && changed.keys.all { key -> base.definitions.any { it.id == key } })
        val fields = changed.entries.joinToString(",") { (key, decision) ->
            "${quoted(key)}:{\"is_reviewed\":${decision.isReviewed},\"reviewed_value\":${value(decision.value)}}"
        }
        return bounded("{\"run_id\":${quoted(base.target.runId)},\"expected_revision\":${base.revision},\"expected_status\":${quoted(base.status)},\"fields\":{$fields}}")
    }
    fun revision(base: ReviewSnapshot): ByteArray {
        require(base.supportsLegacyActions) { "This snapshot does not support legacy confirmation" }
        return bounded("{\"run_id\":${quoted(base.target.runId)},\"expected_revision\":${base.revision}}")
    }

}

interface ReviewGateway {
    /** Synchronous check of the originally bound lease, never a cached owner-string check. */
    fun verify()
    suspend fun load(): ReviewSnapshot
    suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot
    suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot
    /** Explicit opt-in prevents legacy adapters from silently dropping table edits. */
    suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>,
        edits: vn.edu.docintel.android.invoice.InvoiceEdits?): ReviewSnapshot =
        throw UnsupportedOperationException("Typed invoice saves are not implemented by this adapter")
    suspend fun confirmInvoice(base: ReviewSnapshot): ReviewSnapshot =
        throw UnsupportedOperationException("Typed invoice confirmation is not implemented by this adapter")
    suspend fun export(base: ReviewSnapshot): ByteArray
}

class ReviewHttpException(val status: Int) : java.io.IOException("Review API status $status")

interface ExportDestination {
    /** Caller owns bytes; destination checks authorization before opening/every chunk. */
    suspend fun write(bytes: ByteArray, verify: () -> Unit)
}
