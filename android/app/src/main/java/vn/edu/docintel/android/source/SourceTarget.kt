package vn.edu.docintel.android.source

import java.io.IOException
import vn.edu.docintel.android.review.ReviewTarget
import vn.edu.docintel.android.upload.ProductDocument

/** Identity includes the run and input digest even though the source image URL is document-scoped. */
data class SourceTarget(val review: ReviewTarget, val frame: SourceFrame) {
    override fun toString() = "SourceTarget[frame=${frame.width}x${frame.height},identity redacted]"

    companion object {
        fun fromProduct(document: ProductDocument): SourceTarget {
            val root = document.payload
            sourceCheck(root["document_id"] == document.documentId && root["input_sha256"] == document.sha256)
            val run = sourceObject(root["run"])
            sourceCheck(run["run_id"] == document.runId)
            val identity = try {
                ReviewTarget(document.documentId, document.runId, document.sha256, document.documentType)
            } catch (_: IllegalArgumentException) { throw IOException("Invalid source identity") }
            return SourceTarget(identity, SourceFrame(dimension(root["image_width"]), dimension(root["image_height"])))
        }

        private fun dimension(value: Any?): Int {
            val number = value as? Long ?: throw IOException("Invalid source dimensions")
            sourceCheck(number in 1..Int.MAX_VALUE.toLong())
            return number.toInt()
        }
    }
}

internal fun sourceCheck(valid: Boolean) { if (!valid) throw IOException("Invalid source evidence contract") }
internal fun sourceObject(value: Any?): Map<*, *> = value as? Map<*, *> ?: throw IOException("Expected source object")
internal fun sourceArray(value: Any?): List<*> = value as? List<*> ?: throw IOException("Expected source array")
internal fun sourceText(value: Any?, limit: Int = 256): String =
    (value as? String)?.takeIf { it.isNotBlank() && it.length <= limit }
        ?: throw IOException("Invalid source identifier")
