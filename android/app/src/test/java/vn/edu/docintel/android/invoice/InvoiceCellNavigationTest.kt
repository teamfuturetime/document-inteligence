package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceCellNavigationTest {
    @Test fun emptyAndSingleRowNeverWrap() {
        assertNull(InvoiceCellNavigation.move(emptyList(), null))
        val first = InvoiceAddress("product_code", "a")
        val last = InvoiceAddress("line_amount", "a")
        assertEquals(first, InvoiceCellNavigation.move(listOf("a"), null))
        assertNull(InvoiceCellNavigation.move(listOf("a"), null, true))
        assertNull(InvoiceCellNavigation.move(listOf("a"), first, true))
        assertNull(InvoiceCellNavigation.move(listOf("a"), last))
    }

    @Test fun twoHundredRowsTraverseEveryColumnInCurrentOrderInBothDirections() {
        val rows = (1..200).map { it.toString(16).padStart(32, '0') }
        val expected = rows.flatMap { row -> InvoiceCellNavigation.columns.map { InvoiceAddress(it, row) } }
        var current: InvoiceAddress? = null
        expected.forEach { next -> current = InvoiceCellNavigation.move(rows, current); assertEquals(next, current) }
        assertNull(InvoiceCellNavigation.move(rows, current))
        expected.dropLast(1).reversed().forEach { previous ->
            current = InvoiceCellNavigation.move(rows, current, true); assertEquals(previous, current)
        }
        assertNull(InvoiceCellNavigation.move(rows, current, true))
    }

    @Test fun reorderedAndDeletedRowsUseIdentityNeverProductCodeOrOldIndex() {
        val end = InvoiceAddress("line_amount", "a")
        assertEquals(InvoiceAddress("product_code", "c"), InvoiceCellNavigation.move(listOf("b", "a", "c"), end))
        assertEquals(InvoiceAddress("line_amount", "b"), InvoiceCellNavigation.move(listOf("b", "a", "c"), InvoiceAddress("product_code", "a"), true))
        assertNull(InvoiceCellNavigation.move(listOf("b", "c"), end))
        assertNull(InvoiceCellNavigation.move(listOf("a"), InvoiceAddress("unknown", "a")))
    }
}
