package vn.edu.docintel.android.review

import vn.edu.docintel.android.upload.DocumentValue

data class ReviewTarget(val documentId: String, val runId: String, val inputSha256: String, val documentType: String) {
    init {
        require(Regex("[0-9a-f]{32}").matches(documentId) && Regex("[0-9a-f]{32}").matches(runId))
        require(Regex("[0-9a-f]{64}").matches(inputSha256))
        require(documentType in setOf("hoa_don", "don_de_nghi"))
    }
}

data class ReviewDefinition(val id: String, val label: String, val valueType: String, val required: Boolean)

/** Absent map entry is not a deletion; false restores machine, true+Missing deletes. */
data class ReviewDecision(val isReviewed: Boolean, val value: DocumentValue) {
    init { require(isReviewed || value == DocumentValue.Missing) }
    override fun toString() = "ReviewDecision[isReviewed=$isReviewed, value redacted]"
}

data class ReviewValidation(val fieldId: String, val code: String, val message: String)
data class ReviewConfidence(val score: Double?, val method: String)

data class ReviewSnapshot(
    val target: ReviewTarget,
    val revision: Long,
    val status: String,
    val definitions: List<ReviewDefinition>,
    val machine: Map<String, DocumentValue>,
    val decisions: Map<String, ReviewDecision>,
    val effective: Map<String, DocumentValue>,
    val validation: List<ReviewValidation>,
    val confidence: Map<String, ReviewConfidence> = emptyMap(),
    val dataOrigin: String = "synthetic",
    val invoice: vn.edu.docintel.android.invoice.InvoiceSnapshot? = null,
    val historical: Boolean = false,
    val sourceDocument: vn.edu.docintel.android.upload.ProductDocument? = null,
) {
    init { require(revision >= 1 && status in setOf("draft", "confirmed")) }
    val supportsLegacyActions get() = invoice == null && !historical
    val confirmed get() = status == "confirmed"
    val valid get() = validation.isEmpty() && (invoice == null || invoice.validationKnown && invoice.errors.isEmpty())
    override fun toString() = "ReviewSnapshot[revision=$revision,status=$status,content redacted]"
}

/** Keep local text distinct from an explicit-null action, including an empty editor. */
fun reviewText(definition: ReviewDefinition, text: String): ReviewDecision {
    val number = if (definition.valueType == "integer" && Regex("-?[0-9]+").matches(text)) text.toLongOrNull() else null
    return ReviewDecision(true, if (number != null) DocumentValue.Integer(number) else DocumentValue.Text(text))
}

fun reviewDisplay(value: DocumentValue): String = when (value) {
    DocumentValue.Missing -> "null"
    is DocumentValue.Integer -> value.number.toString()
    is DocumentValue.Text -> if (value.text.isEmpty()) "\"\"" else value.text
}

data class ReviewComparison(val original: ReviewSnapshot, val latest: ReviewSnapshot, val local: Map<String, ReviewDecision>,
    val localInvoice: vn.edu.docintel.android.invoice.InvoiceEdits? = null) {
    val sameRun get() = original.target == latest.target
    override fun toString() = "ReviewComparison[content redacted]"
}

data class ExportMetadata(val target: ReviewTarget, val revision: Long, val sizeBytes: Int, val sha256: String) {
    val filename get() = "document-${target.documentId}-r$revision.json"
}
