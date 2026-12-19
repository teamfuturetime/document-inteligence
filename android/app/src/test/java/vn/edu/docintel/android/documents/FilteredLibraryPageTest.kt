package vn.edu.docintel.android.documents

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class FilteredLibraryPageTest {
    private fun wire(rows: List<*>, total: Long) = mapOf("items" to rows, "total" to total, "limit" to 10L, "offset" to 0L)
    @Test fun matchingRowsKeepTheServersTotalWithoutApplyingALocalFilter() {
        val request = PageRequest(filters = DocumentFilters(LibraryDocumentType.INVOICE, LibraryStatus.SUCCEEDED))
        val page = LibraryPage.fromWire(wire(listOf(summaryWire()), 11), request)
        assertEquals(11, page.total); assertEquals(1, page.items.size); assertEquals(request.filters, page.next!!.filters)
        val empty = LibraryPage.fromWire(wire(emptyList<Any>(), 0), request)
        assertTrue(empty.items.isEmpty()); assertNull(empty.next)
    }
    @Test fun wrongTypeOrStatusResponsesAreRejectedInsteadOfSilentlyHidden() {
        val request = PageRequest(filters = DocumentFilters(LibraryDocumentType.INVOICE, LibraryStatus.SUCCEEDED))
        for (row in listOf(summaryWire() + ("document_type" to "don_de_nghi"), summaryWire() + ("status" to "queued"))) {
            assertThrows(IOException::class.java) { LibraryPage.fromWire(wire(listOf(row), 1), request) }
        }
        assertThrows(IOException::class.java) {
            LibraryPage.fromWire(wire(listOf(summaryWire(), summaryWire(2) + ("status" to "failed")), 2), request)
        }
    }
}
