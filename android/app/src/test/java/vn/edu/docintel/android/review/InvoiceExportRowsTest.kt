package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceMapping

class InvoiceExportRowsTest {
    private val base = invoiceExportFixture()
    private val saved = requireNotNull(base.invoice).rows
    @Suppress("UNCHECKED_CAST")
    private val rows = invoiceExportData(base)["items"] as List<Map<String, Any?>>
    @Test fun comparesOrderedRowsWithoutDemandingInternalRowIdsOrUniqueProductCodes() {
        assertEquals(listOf("001", "001"), rows.map { it["product_code"] })
        assertEquals(listOf("1.50", "2.00"), rows.map { it["quantity"] })
        assertTrue(rows.all { "row_id" !in it })
        InvoiceExportRows.verify(rows, saved)
        InvoiceExportRows.verify(emptyList<Any>(), emptyList())
    }
    @Test fun rejectsDroppedAddedReorderedOrRenumberedRows() {
        for (bad in listOf(rows.dropLast(1), rows + rows.last(), rows.reversed(),
            listOf(rows[0] + ("line_no" to 0L), rows[1]), listOf(rows[0], rows[1] + ("line_no" to 1L)),
            listOf(rows[0] + ("line_no" to "1"), rows[1]))) {
            assertThrows(IOException::class.java) { InvoiceExportRows.verify(bad, saved) }
        }
        assertThrows(IOException::class.java) { InvoiceExportRows.verify(rows, saved.reversed()) }
    }
    @Test fun everyCellMustBePresentWithItsExactSavedTypeAndValue() {
        for (key in InvoiceMapping.COLUMNS) {
            assertThrows(IOException::class.java) { InvoiceExportRows.verify(listOf(rows[0] - key, rows[1]), saved) }
            assertThrows(IOException::class.java) { InvoiceExportRows.verify(listOf(rows[0] + (key to "changed"), rows[1]), saved) }
        }
        for ((key, value) in listOf("product_code" to "1", "quantity" to "1.5", "unit" to "", "unit_price" to null,
            "line_amount" to 0L, "discount_amount" to 1L, "row_id" to saved.first().rowId)) {
            assertThrows(IOException::class.java) { InvoiceExportRows.verify(listOf(rows[0] + (key to value), rows[1]), saved) }
        }
    }
    @Test fun rejectsNonArraysNonObjectsAndExcessiveRows() {
        for (bad in listOf(null, "items", mapOf("items" to rows), listOf(null, rows[1]), listOf(1L, rows[1]))) {
            assertThrows(IOException::class.java) { InvoiceExportRows.verify(bad, saved) }
        }
        val tooMany = List(201) { index -> saved.first().copy(lineNo = index + 1) }
        val tooManyWire = List(201) { index -> rows.first() + ("line_no" to (index + 1).toLong()) }
        assertThrows(IOException::class.java) { InvoiceExportRows.verify(tooManyWire, tooMany) }
    }
}
