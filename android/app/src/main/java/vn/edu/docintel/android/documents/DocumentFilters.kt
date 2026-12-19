package vn.edu.docintel.android.documents

enum class LibraryDocumentType(val wire: String) { INVOICE("hoa_don"), APPLICATION("don_de_nghi") }
enum class LibraryStatus(val wire: String) {
    QUEUED("queued"), RUNNING("running"), SUCCEEDED("succeeded"), FAILED("failed"), UNAVAILABLE("unavailable"),
}

/** Fixed contract values only: filters never become arbitrary query text or local-only predicates. */
data class DocumentFilters(val type: LibraryDocumentType? = null, val status: LibraryStatus? = null) {
    val active get() = type != null || status != null
    val parameters: List<Pair<String, String>> get() = buildList {
        type?.let { add("document_type" to it.wire) }
        status?.let { add("status" to it.wire) }
    }
    fun matches(row: LibrarySummary) = (type == null || row.documentType == type.wire) && (status == null || row.status == status.wire)

    companion object {
        fun fromWire(type: String?, status: String?): DocumentFilters {
            val kind = if (type.isNullOrEmpty()) null else LibraryDocumentType.entries.singleOrNull { it.wire == type }
                ?: throw IllegalArgumentException("Unsupported document type filter")
            val state = if (status.isNullOrEmpty()) null else LibraryStatus.entries.singleOrNull { it.wire == status }
                ?: throw IllegalArgumentException("Unsupported document status filter")
            return DocumentFilters(kind, state)
        }
    }
}
