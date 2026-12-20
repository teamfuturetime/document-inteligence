package vn.edu.docintel.android.source

/** Index only spans referenced by review fields, preserving the backend definition order. */
internal class EvidenceIndex(evidence: SourceEvidence) {
    val fields = evidence.fields.values.toList()
    private val ownersBySpan = fields.flatMap { field -> field.spanIds.map { it to field.id } }
        .groupBy({ it.first }, { it.second })
    val spans = evidence.spans.values.filter { it.id in ownersBySpan }

    fun fieldsFor(spanId: String): List<String> = ownersBySpan[spanId].orEmpty()

    fun fieldFor(spanId: String, active: String?): String? {
        val fields = fieldsFor(spanId)
        return if (active in fields) active else fields.firstOrNull()
    }
}
