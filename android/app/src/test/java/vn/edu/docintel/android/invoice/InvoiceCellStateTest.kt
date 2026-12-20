package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceCellStateTest {
    @Test fun persistedDecisionsAreNotMislabeledAsLocalDrafts() {
        val address=InvoiceAddress("buyer_name")
        val base=InvoiceEdits(mapOf("buyer_name" to InvoiceEdit(null)),emptyList())
        assertEquals(InvoiceCellState.PERSISTED,invoiceCellState(base,base,address))
        val other=InvoiceDraft.change(base,InvoiceAddress("subtotal"),InvoiceEdit("0"))
        assertEquals(InvoiceCellState.PERSISTED,invoiceCellState(base,other,address))
        assertEquals(InvoiceCellState.LOCAL_RESTORE,invoiceCellState(base,InvoiceDraft.change(base,address,null),address))
    }
    @Test fun explicitNullEmptyZeroAndMachineRemainDistinct() {
        val base=InvoiceEdits(emptyMap(),emptyList());val address=InvoiceAddress("buyer_name")
        assertEquals(InvoiceCellState.MACHINE,invoiceCellState(base,base,address))
        for((raw,expected) in listOf(null to InvoiceCellState.LOCAL_NULL,"" to InvoiceCellState.LOCAL_EMPTY,"0" to InvoiceCellState.LOCAL_VALUE)) {
            assertEquals(expected,invoiceCellState(base,InvoiceDraft.change(base,address,InvoiceEdit(raw)),address))
        }
    }
}
