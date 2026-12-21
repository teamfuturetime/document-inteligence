package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.text.withinCodePointLimit
import vn.edu.docintel.android.upload.DocumentValue

/** The v2 protocol is explicit; legacy request builders remain closed to v2. */
object InvoiceReviewRequests {
    private val fields = setOf("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
    private val rowId = Regex("[0-9a-f]{32}")

    internal fun supports(base: ReviewSnapshot) = !base.historical && base.target.documentType == "hoa_don" &&
        base.invoice != null && base.definitions.size == fields.size && base.definitions.map { it.id }.toSet() == fields

    internal fun requireBase(base: ReviewSnapshot): InvoiceSnapshot {
        require(supports(base)) { "A complete current invoice snapshot is required" }
        return requireNotNull(base.invoice)
    }

    fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits? = null): ByteArray {
        val invoice = requireBase(base)
        val replacement = edits?.takeUnless { it == InvoiceDraft.initial(invoice) }
        require(changed.keys.all { it in fields })
        require(changed.isNotEmpty() || replacement != null) { "No changed review values" }
        changed.values.forEach { decision ->
            val text = (decision.value as? DocumentValue.Text)?.text
            require(text == null || text.withinCodePointLimit(InvoiceDraft.MAX_VALUE_CODE_POINTS))
        }
        replacement?.let(::validate)
        return BoundedReviewWriter.body {
            append("{\"run_id\":${ReviewWriteJson.quoted(base.target.runId)},\"expected_revision\":${base.revision},")
            append("\"expected_status\":${ReviewWriteJson.quoted(base.status)},\"fields\":{")
            changed.entries.forEachIndexed { index, (key, value) ->
                if (index != 0) append(",")
                append("${ReviewWriteJson.quoted(key)}:{\"is_reviewed\":${value.isReviewed},\"reviewed_value\":${ReviewWriteJson.value(value.value)}}")
            }
            append("}")
            if (replacement != null) {
                append(",\"invoice_edits\":{\"header\":")
                cells(replacement.header)
                append(",\"rows\":[")
                replacement.rows.forEachIndexed { index, row ->
                    if (index != 0) append(",")
                    append("{\"row_id\":${ReviewWriteJson.quoted(row.rowId)},\"cells\":")
                    cells(row.cells)
                    append("}")
                }
                append("]}")
            }
            append("}")
        }
    }

    fun revision(base: ReviewSnapshot): ByteArray {
        requireBase(base)
        require(base.valid && !base.confirmed) { "Only a validated persisted draft can be confirmed" }
        return BoundedReviewWriter.body {
            append("{\"run_id\":${ReviewWriteJson.quoted(base.target.runId)},\"expected_revision\":${base.revision}}")
        }
    }

    private fun validate(value: InvoiceEdits) {
        require(value.header.keys.all { it in InvoiceMapping.HEADER })
        require(value.rows.size <= InvoiceDraft.MAX_ROWS)
        require(value.rows.map { it.rowId }.toSet().size == value.rows.size)
        value.rows.forEach {
            require(rowId.matches(it.rowId) && it.cells.keys.all { key -> key in InvoiceMapping.COLUMNS })
        }
        (value.header.values.asSequence() + value.rows.asSequence().flatMap { it.cells.values.asSequence() }).forEach {
            require(it.reviewedValue?.withinCodePointLimit(InvoiceDraft.MAX_VALUE_CODE_POINTS) != false)
        }
    }

    private fun BoundedReviewWriter.cells(values: Map<String, InvoiceEdit>) {
        append("{")
        values.entries.forEachIndexed { index, (key, value) ->
            if (index != 0) append(",")
            val raw = value.reviewedValue?.let(ReviewWriteJson::quoted) ?: "null"
            append("${ReviewWriteJson.quoted(key)}:{\"is_reviewed\":true,\"reviewed_value\":$raw}")
        }
        append("}")
    }
}
