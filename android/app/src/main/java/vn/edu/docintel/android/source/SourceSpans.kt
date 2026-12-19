package vn.edu.docintel.android.source

import java.util.Collections
import vn.edu.docintel.android.upload.ProductDocument

/** Text is deliberately omitted: the viewer only needs IDs and source-frame geometry. */
data class SourceSpan(val id: String, val box: SourceBox)

object SourceSpans {
    const val MAX_SPANS = 16_384

    fun fromProduct(document: ProductDocument, target: SourceTarget = SourceTarget.fromProduct(document)): Map<String, SourceSpan> {
        sourceCheck(target == SourceTarget.fromProduct(document))
        val run = sourceObject(document.payload["run"])
        val spans = sourceArray(run["spans"])
        sourceCheck(spans.size <= MAX_SPANS)
        val result = linkedMapOf<String, SourceSpan>()
        for (raw in spans) {
            val span = sourceObject(raw)
            val id = sourceText(span["span_id"])
            sourceCheck(id !in result && span["page_index"] == 0L)
            val box = sourceArray(span["box"])
            sourceCheck(box.size == 4)
            fun coordinate(index: Int): Double {
                val number = box[index]
                sourceCheck(number is Long || number is Double)
                return (number as Number).toDouble()
            }
            result[id] = SourceSpan(id, target.frame.box(coordinate(0), coordinate(1), coordinate(2), coordinate(3)))
        }
        return Collections.unmodifiableMap(result)
    }
}
