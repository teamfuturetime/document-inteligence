package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceDraftValueTest {
    @Test fun monetaryTextNeverRoundsOrRecalculatesOtherCells() {
        val row="a".repeat(32)
        val base=InvoiceEdits(emptyMap(),listOf(InvoiceEditedRow(row,emptyMap())))
        for(raw in listOf("90071992547409919999999","0.00000000000001","0001","0","")) {
            val draft=InvoiceDraft.change(base,InvoiceAddress("unit_price",row),InvoiceEdit(raw))
            assertEquals(raw,draft.rows.single().cells.getValue("unit_price").reviewedValue)
            assertFalse(draft.rows.single().cells.containsKey("line_amount"))
            assertTrue(draft.header.isEmpty())
        }
    }
    @Test fun rowDiscountAndInvoiceDiscountAreIndependentAddresses() {
        val row="a".repeat(32)
        var draft=InvoiceEdits(emptyMap(),listOf(InvoiceEditedRow(row,emptyMap())))
        draft=InvoiceDraft.change(draft,InvoiceAddress("discount_amount"),InvoiceEdit("1000"))
        draft=InvoiceDraft.change(draft,InvoiceAddress("discount_amount",row),InvoiceEdit("0"))
        assertEquals("1000",draft.header.getValue("discount_amount").reviewedValue)
        assertEquals("0",draft.rows.single().cells.getValue("discount_amount").reviewedValue)
        draft=InvoiceDraft.change(draft,InvoiceAddress("discount_amount",row),null)
        assertEquals("1000",draft.header.getValue("discount_amount").reviewedValue)
    }
    @Test fun includedAddedAndUnknownTaxAreNotCoerced() {
        for(raw in listOf("yes","no",null)) {
            val draft=InvoiceDraft.change(InvoiceEdits(emptyMap(),emptyList()),InvoiceAddress("tax_included"),InvoiceEdit(raw))
            assertTrue(draft.header.containsKey("tax_included"))
            assertEquals(raw,draft.header.getValue("tax_included").reviewedValue)
        }
    }
}
