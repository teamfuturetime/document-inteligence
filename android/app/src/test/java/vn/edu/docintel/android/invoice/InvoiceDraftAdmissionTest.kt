package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test

class InvoiceDraftAdmissionTest {
    private val id="a".repeat(32)
    private val initial=InvoiceEdits(emptyMap(),listOf(InvoiceEditedRow(id,emptyMap())))
    @Test fun generatedRowIdentityMustBeCanonicalAndUniqueWithoutRetrying() {
        for(bad in listOf(id,"A".repeat(32),"a".repeat(31),"../row","0".repeat(33))) {
            var calls=0
            assertThrows(IllegalArgumentException::class.java){InvoiceDraft.add(initial){calls++;bad}}
            assertEquals(1,calls);assertEquals(listOf(id),initial.rows.map{it.rowId})
        }
    }
    @Test fun unknownRowAndFieldAddressesFailWithoutChangingAnyDraftValue() {
        for(address in listOf(InvoiceAddress("quantity"),InvoiceAddress("buyer_name",id),InvoiceAddress("quantity","b".repeat(32)))) {
            assertThrows(IllegalArgumentException::class.java){InvoiceDraft.change(initial,address,InvoiceEdit("test"))}
        }
        assertThrows(IllegalArgumentException::class.java){InvoiceDraft.remove(initial,"b".repeat(32))}
        assertTrue(initial.header.isEmpty());assertTrue(initial.rows.single().cells.isEmpty())
    }
}
