package vn.edu.docintel.android.documents

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Android JsonReader validation for a globally filtered server result. */
class LibraryFilteredJsonTest {
    private val query = PageRequest(filters = DocumentFilters(LibraryDocumentType.INVOICE, LibraryStatus.SUCCEEDED))
    private fun page(row: JSONObject = libraryWireRow()) = JSONObject().put("items", JSONArray().put(row))
        .put("limit", 10).put("offset", 0).put("total", 37)
    @Test fun filteredResponseKeepsServerTotalAndTheWholeQueryOnNextPage() {
        val parsed = LibraryJson.page(page().toString().toByteArray(), query)
        assertEquals(37, parsed.total)
        assertEquals(1, parsed.items.size)
        assertEquals(query.copy(offset = 10), parsed.next)
        assertEquals(query.filters, parsed.request.filters)
    }
    @Test fun anyNonmatchingRowRejectsTheWholeResponseRatherThanHidingRowsLocally() {
        for (wrong in listOf(libraryWireRow().put("document_type", "don_de_nghi"), libraryWireRow().put("status", "running"))) {
            val raw = page().put("items", JSONArray().put(libraryWireRow()).put(wrong.put("document_id", "f".repeat(32))))
            assertThrows(IOException::class.java) { LibraryJson.page(raw.toString().toByteArray(), query) }
        }
        val empty = page().put("items", JSONArray()).put("total", 0)
        val parsed = LibraryJson.page(empty.toString().toByteArray(), query)
        assertTrue(parsed.items.isEmpty()); assertNull(parsed.next); assertEquals(query, parsed.request)
    }
}
