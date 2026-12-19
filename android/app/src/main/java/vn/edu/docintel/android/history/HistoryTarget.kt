package vn.edu.docintel.android.history

import vn.edu.docintel.android.upload.ProductDocument

/** History is scoped to the selected latest detail, never a supplied URL or an old run editor. */
data class HistoryTarget(val documentId: String, val latestRunId: String, val sha256: String) {
    init { require(id.matches(documentId) && id.matches(latestRunId) && Regex("[0-9a-f]{64}").matches(sha256)) }
    override fun toString() = "HistoryTarget[identity redacted]"
    companion object {
        internal val id = Regex("[0-9a-f]{32}")
        fun fromDocument(document: ProductDocument) = HistoryTarget(document.documentId, document.runId, document.sha256)
    }
}
