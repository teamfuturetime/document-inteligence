package vn.edu.docintel.android.documents

import java.io.IOException

/** Metadata only. A row is never an authoritative review snapshot or a write permission. */
data class LibrarySummary(
    val documentId: String, val runId: String, val filename: String, val documentType: String,
    val status: String, val reviewStatus: String?, val inputSha256: String,
    val imageWidth: Int, val imageHeight: Int, val dataOrigin: String, val createdAt: String,
) {
    override fun toString() = "LibrarySummary[status=$status,content redacted]"

    companion object {
        fun fromWire(raw: Any?): LibrarySummary {
            val row = libraryObject(raw)
            val document = libraryText(row["document_id"], 32).also { libraryCheck(hexId.matches(it)) }
            val run = libraryText(row["latest_run_id"], 32).also { libraryCheck(hexId.matches(it)) }
            val digest = libraryText(row["input_sha256"], 64).also { libraryCheck(Regex("[0-9a-f]{64}").matches(it)) }
            val type = libraryText(row["document_type"]).also { libraryCheck(it in setOf("hoa_don", "don_de_nghi")) }
            val status = libraryText(row["status"]).also { libraryCheck(it in states) }
            libraryCheck(row.containsKey("review_status"))
            val review = row["review_status"]?.let { libraryText(it).also { value -> libraryCheck(value in setOf("draft", "confirmed")) } }
            val origin = libraryText(row["data_origin"]).also { libraryCheck(it in setOf("synthetic", "sample")) }
            return LibrarySummary(document, run, libraryText(row["filename"], 1000), type, status, review, digest,
                libraryInt(row["image_width"], 1), libraryInt(row["image_height"], 1), origin, libraryText(row["created_at"], 64))
        }
    }
}

internal val hexId = Regex("[0-9a-f]{32}")
internal val states = setOf("queued", "running", "succeeded", "failed", "unavailable")
internal fun libraryCheck(valid: Boolean) { if (!valid) throw IOException("Invalid document library contract") }
internal fun libraryObject(value: Any?): Map<*, *> = value as? Map<*, *> ?: throw IOException("Expected document library object")
internal fun libraryText(value: Any?, max: Int = 128): String =
    (value as? String)?.takeIf { it.isNotBlank() && it.length <= max } ?: throw IOException("Invalid document library text")
internal fun libraryInt(value: Any?, minimum: Int = 0): Int {
    val number = value as? Long ?: throw IOException("Invalid document library integer")
    libraryCheck(number in minimum.toLong()..Int.MAX_VALUE.toLong())
    return number.toInt()
}
