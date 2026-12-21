package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceDraftOwnershipTest {
    @Test fun initialDraftOwnsItsCollectionsInsteadOfAliasingPersistedEdits() {
        val header=mutableMapOf("buyer_name" to InvoiceEdit(null))
        val cells=mutableMapOf("product_code" to InvoiceEdit("001"))
        val rows=mutableListOf(InvoiceEditedRow("a".repeat(32),cells))
        val persisted=InvoiceEdits(header,rows)
        val snapshot=InvoiceSnapshot(InvoiceMachine(emptyMap(),emptyList()),persisted,emptyMap(),emptyList(),emptyList(),emptyList(),emptyList())
        val local=InvoiceDraft.initial(snapshot)
        header.clear();cells.clear();rows.clear()
        assertTrue(local.header.containsKey("buyer_name"))
        assertNull(local.header.getValue("buyer_name").reviewedValue)
        assertEquals("001",local.rows.single().cells.getValue("product_code").reviewedValue)
    }
    @Test fun exposedCollectionsCannotMutateAnEarlierDraft() {
        val initial=InvoiceDraft.add(InvoiceEdits(emptyMap(),emptyList()))
        val id=initial.rows.single().rowId
        val changed=InvoiceDraft.change(initial,InvoiceAddress("quantity",id),InvoiceEdit("1.5"))
        assertThrows(UnsupportedOperationException::class.java){(changed.rows as MutableList<InvoiceEditedRow>).clear()}
        assertThrows(UnsupportedOperationException::class.java){(changed.rows.single().cells as MutableMap<String,InvoiceEdit>).clear()}
        assertTrue(initial.rows.single().cells.isEmpty())
    }
}
