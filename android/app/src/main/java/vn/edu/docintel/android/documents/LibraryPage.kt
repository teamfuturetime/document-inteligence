package vn.edu.docintel.android.documents

import java.io.IOException
import java.util.Collections

data class LibraryPage(val request: PageRequest, val total: Int, val items: List<LibrarySummary>) {
    val previous get() = request.previous()
    val next get() = request.next(total.toLong())
    override fun toString() = "LibraryPage[offset=${request.offset},count=${items.size},content redacted]"

    companion object {
        fun fromWire(raw: Any?, expected: PageRequest): LibraryPage {
            val root = libraryObject(raw)
            val limit = libraryInt(root["limit"], 1)
            val offset = libraryInt(root["offset"])
            val total = libraryInt(root["total"])
            libraryCheck(limit == expected.limit && offset == expected.offset)
            val rows = root["items"] as? List<*> ?: throw IOException("Expected document library rows")
            libraryCheck(rows.size <= limit && rows.size.toLong() <= maxOf(0L, total.toLong() - offset))
            val items = rows.map(LibrarySummary::fromWire)
            libraryCheck(items.map { it.documentId }.toSet().size == items.size)
            // Never hide mismatched rows locally and present a fabricated total/page.
            libraryCheck(items.all(expected.filters::matches))
            return LibraryPage(expected, total, Collections.unmodifiableList(items))
        }
    }
}
