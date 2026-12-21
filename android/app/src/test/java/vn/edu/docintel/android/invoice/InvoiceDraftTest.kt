package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceDraftTest {
    @Test fun valuesRemainRawAndRestoreDiffersFromExplicitNull() {
        val base=InvoiceEdits(emptyMap(),listOf(InvoiceEditedRow("a".repeat(32),emptyMap())))
        val address=InvoiceAddress("quantity","a".repeat(32))
        for(raw in listOf("1.5","001","0","",null)) {
            val changed=InvoiceDraft.change(base,address,InvoiceEdit(raw))
            assertTrue(changed.rows.single().cells.containsKey("quantity"))
            assertEquals(raw,changed.rows.single().cells.getValue("quantity").reviewedValue)
            assertEquals(base,InvoiceDraft.change(changed,address,null))
            assertTrue(base.rows.single().cells.isEmpty())
        }
    }
    @Test fun rowIdentityDoesNotDependOnDuplicateProductCodesOrPosition() {
        var value=InvoiceEdits(emptyMap(),emptyList())
        repeat(2){value=InvoiceDraft.add(value)}
        val ids=value.rows.map{it.rowId};assertEquals(2,ids.toSet().size)
        for(id in ids)value=InvoiceDraft.change(value,InvoiceAddress("product_code",id),InvoiceEdit("001"))
        value=InvoiceDraft.remove(value,ids.first())
        value=InvoiceDraft.change(value,InvoiceAddress("quantity",ids.last()),InvoiceEdit("1.5"))
        assertEquals(ids.last(),value.rows.single().rowId)
        assertEquals("001",value.rows.single().cells.getValue("product_code").reviewedValue)
    }
    @Test fun unicodeAndRowLimitsRejectInsteadOfTruncating() {
        val base=InvoiceEdits(emptyMap(),emptyList());val address=InvoiceAddress("buyer_name")
        val text=String(Character.toChars(0x1f600)).repeat(2048)
        assertEquals(text,InvoiceDraft.change(base,address,InvoiceEdit(text)).header.getValue("buyer_name").reviewedValue)
        assertThrows(IllegalArgumentException::class.java){InvoiceDraft.change(base,address,InvoiceEdit(text+"x"))}
        var rows=base;repeat(200){rows=InvoiceDraft.add(rows)}
        val full=rows;assertThrows(IllegalArgumentException::class.java){InvoiceDraft.add(full)}
        assertEquals(200,rows.rows.size)
        rows.rows.map{it.rowId}.forEach{rows=InvoiceDraft.remove(rows,it)}
        assertTrue(rows.rows.isEmpty())
    }
}
