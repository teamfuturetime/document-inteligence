package vn.edu.docintel.android.invoice
import org.junit.Assert.*
import org.junit.Test
class InvoiceDeleteUndoTest {
 @Test fun everyPositionRestoresExactRawEditsAndDuplicateCodes() {
  for(size in listOf(1,3)) for(index in 0 until size) {
   val before=InvoiceEdits(mapOf("buyer_name" to InvoiceEdit("kept")),(0 until size).map{ i->InvoiceEditedRow(i.toString(16).padStart(32,'0'),mapOf("product_code" to InvoiceEdit("001"),"quantity" to InvoiceEdit("1.5"),"unit_price" to InvoiceEdit("0"),"unit" to InvoiceEdit(""),"product_name" to InvoiceEdit(null)))})
   val record=InvoiceDraft.deleted(before,before.rows[index].rowId)
   assertEquals(before,InvoiceDraft.restore(InvoiceDraft.remove(before,record.rowId),record))
  }
 }
 @Test fun restorePreservesLaterEditsAndRejectsFullOrDuplicateTable() {
  val before=InvoiceDraft.add(InvoiceEdits(emptyMap(),emptyList()))
  val record=InvoiceDraft.deleted(before,before.rows.single().rowId)
  var current=InvoiceDraft.add(InvoiceDraft.remove(before,record.rowId))
  current=InvoiceDraft.change(current,InvoiceAddress("buyer_name"),InvoiceEdit("later"))
  assertEquals("later",InvoiceDraft.restore(current,record).header.getValue("buyer_name").reviewedValue)
  assertThrows(IllegalArgumentException::class.java){InvoiceDraft.restore(before,record)}
  while(current.rows.size<200)current=InvoiceDraft.add(current)
  val full=current
  assertThrows(IllegalArgumentException::class.java){InvoiceDraft.restore(full,record)}
  assertEquals(200,full.rows.size)
 }
}
