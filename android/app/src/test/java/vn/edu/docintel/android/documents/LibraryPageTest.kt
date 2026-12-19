package vn.edu.docintel.android.documents

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LibraryPageTest {
    private fun wire(items: List<*> = listOf(summaryWire()), total: Long = 11, offset: Long = 0) =
        mapOf("items" to items, "total" to total, "limit" to 10L, "offset" to offset)
    @Test fun pagesEchoTheRequestAndKeepItemsImmutable() {
        val first = LibraryPage.fromWire(wire(), PageRequest())
        assertEquals(11, first.total); assertEquals(PageRequest(10, 10), first.next)
        assertNull(first.previous)
        assertThrows(UnsupportedOperationException::class.java) { (first.items as MutableList).clear() }
        val emptyLast = LibraryPage.fromWire(wire(emptyList<Any>(), 2, 10), PageRequest(10, 10))
        assertTrue(emptyLast.items.isEmpty()); assertNull(emptyLast.next); assertEquals(PageRequest(), emptyLast.previous)
    }
    @Test fun refusesWrongPageDuplicateRowsAndInconsistentTotals() {
        for (invalid in listOf(wire(offset = 10), wire() + ("limit" to 20L), wire(total = -1),
            wire(total = 0), wire(listOf(summaryWire(), summaryWire())), wire(List(11) { summaryWire(it + 1) }),
            wire() + ("total" to 11.5), wire() - "items")) {
            assertThrows(IOException::class.java) { LibraryPage.fromWire(invalid, PageRequest()) }
        }
    }
}
