package vn.edu.docintel.android.source

import java.util.Collections
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.ProductDocument

data class SourceFieldEvidence(val id: String, val label: String, val spanIds: List<String>)

data class SourceEvidence(
    val target: SourceTarget,
    val spans: Map<String, SourceSpan>,
    val fields: Map<String, SourceFieldEvidence>,
) {
    override fun toString() = "SourceEvidence[${spans.size} spans,${fields.size} fields,content redacted]"

    companion object {
        fun fromProduct(document: ProductDocument): SourceEvidence {
            val target = SourceTarget.fromProduct(document)
            val spans = SourceSpans.fromProduct(document, target)
            val definitions = sourceArray(document.payload["definitions"])
            sourceCheck(definitions.isNotEmpty() && definitions.size <= 64)
            val fields = linkedMapOf<String, SourceFieldEvidence>()
            for (raw in definitions) {
                val definition = sourceObject(raw)
                val id = sourceText(definition["field_id"], 128)
                sourceCheck(id !in fields)
                fields[id] = SourceFieldEvidence(id, sourceText(definition["label"], 512), emptyList())
            }
            val seen = mutableSetOf<String>()
            val predictions = sourceArray(sourceObject(document.payload["run"])["fields"])
            sourceCheck(predictions.size <= definitions.size)
            for (raw in predictions) {
                val field = sourceObject(raw)
                val id = sourceText(field["field_id"], 128)
                sourceCheck(id in fields && seen.add(id))
                val references = sourceArray(field["evidence_span_ids"])
                sourceCheck(references.size <= spans.size)
                val ids = references.map { sourceText(it).also { key -> sourceCheck(key in spans) } }
                sourceCheck(ids.toSet().size == ids.size)
                fields[id] = fields.getValue(id).copy(spanIds = Collections.unmodifiableList(ids))
            }
            document.invoice?.let { invoice ->
                val cells = InvoiceMapping.HEADER.map(invoice::headerCell) + invoice.rows.flatMap(invoice::rowCells)
                for (cell in cells) {
                    val id = cell.address.evidenceKey
                    val ids = cell.evidenceIds()
                    sourceCheck(ids.all { it in spans } && ids.distinct().size == ids.size)
                    val line = invoice.rows.firstOrNull { it.rowId == cell.address.rowId }?.lineNo
                    val label = if (line == null) cell.address.field else "$line ? ${cell.address.field}"
                    fields[id] = SourceFieldEvidence(id, label, ids)
                }
            }
            return SourceEvidence(target, spans, Collections.unmodifiableMap(fields))
        }
    }
}
