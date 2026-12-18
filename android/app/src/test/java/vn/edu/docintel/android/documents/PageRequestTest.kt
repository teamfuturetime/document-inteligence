package vn.edu.docintel.android.documents

import org.junit.Assert.*
import org.junit.Test

class PageRequestTest {
    @Test fun smallExactAndPartialPagesHaveCorrectNavigation() {
        val first = PageRequest()
        assertEquals("limit=10&offset=0", first.query)
        assertNull(first.previous()); assertNull(first.next(0)); assertNull(first.next(9)); assertNull(first.next(10))
        val next = first.next(11)!!
        assertEquals(10, next.offset); assertEquals(first, next.previous()); assertNull(next.next(11))
        assertEquals(0, PageRequest(10, 3).previous()!!.offset)
    }
    @Test fun invalidBudgetsAndOverflowCannotBecomeARequest() {
        for ((limit, offset) in listOf(0 to 0, 101 to 0, 10 to -1)) {
            assertThrows(IllegalArgumentException::class.java) { PageRequest(limit, offset) }
        }
        assertNull(PageRequest(100, Int.MAX_VALUE).next(Long.MAX_VALUE))
        assertThrows(IllegalArgumentException::class.java) { PageRequest().next(-1) }
    }
}
