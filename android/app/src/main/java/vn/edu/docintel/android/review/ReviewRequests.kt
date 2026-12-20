package vn.edu.docintel.android.review

import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.text.withinCodePointLimit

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
    private fun value(value: DocumentValue): String = when (value) {
        DocumentValue.Missing -> "null"
        is DocumentValue.Integer -> value.number.toString()
        is DocumentValue.Text -> { require(value.text.withinCodePointLimit(16_000)); quoted(value.text) }
    }
    private fun bounded(text: String) = text.toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    private fun quoted(text: String): String = buildString {
        append('"')
        var index = 0
        while (index < text.length) {
            val char = text[index++]
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char.code < 32 -> append("\\u" + char.code.toString(16).padStart(4, '0'))
                char.isHighSurrogate() -> {
                    require(index < text.length && text[index].isLowSurrogate())
                    append(char); append(text[index++])
                }
                char.isLowSurrogate() -> throw IllegalArgumentException("Invalid review text encoding")
                else -> append(char)
            }
        }
        append('"')
    }
}

interface ReviewGateway {
    /** Synchronous check of the originally bound lease, never a cached owner-string check. */
    fun verify()
    suspend fun load(): ReviewSnapshot
    suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot
    suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot
    suspend fun export(base: ReviewSnapshot): ByteArray
}

class ReviewHttpException(val status: Int) : java.io.IOException("Review API status $status")

interface ExportDestination {
    /** Caller owns bytes; destination checks authorization before opening/every chunk. */
    suspend fun write(bytes: ByteArray, verify: () -> Unit)
}
