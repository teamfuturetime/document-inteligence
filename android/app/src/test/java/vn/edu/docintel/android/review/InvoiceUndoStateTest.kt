package vn.edu.docintel.android.review
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceUndoStateTest {
 @After fun reset()=Dispatchers.resetMain()
 @Test fun latestOnlyAndStaleCallbacksCannotRestoreAnotherDraft()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("owner",port.value.target,port);advanceUntilIdle()
  val ids=port.value.invoice!!.rows.map{it.rowId}
  model.editInvoice(InvoiceAddress("quantity",ids[0]),"1.5")
  model.removeInvoiceRow(ids[0]);val stale=model.invoiceUndoAction()
  model.removeInvoiceRow(ids[1]);stale();assertTrue(model.state.invoiceDraft!!.rows.isEmpty())
  val undo=model.invoiceUndoAction();undo();undo()
  assertEquals(listOf(ids[1]),model.state.invoiceDraft!!.rows.map{it.rowId})
  assertFalse(model.canUndoInvoiceRow)
  model.discard();model.removeInvoiceRow(ids[0]);val discarded=model.invoiceUndoAction();model.discard();discarded()
  assertFalse(model.state.dirty);assertFalse(model.canUndoInvoiceRow)
  model.removeInvoiceRow(ids[0]);val old=model.invoiceUndoAction()
  model.bind("different-owner:backend",port.value.target,port);advanceUntilIdle();old()
  assertFalse(model.state.dirty);assertFalse(model.canUndoInvoiceRow)
  assertFalse(ReviewViewModel().canUndoInvoiceRow)
  assertEquals(0,port.saves);assertEquals(0,port.confirms);assertEquals(0,port.exports)
 }
 @Test fun pauseBlocksOldCallbackAndFullTableKeepsDraftAndTicket()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("owner",port.value.target,port);advanceUntilIdle()
  val id=port.value.invoice!!.rows.first().rowId
  model.removeInvoiceRow(id)
  while(model.state.invoiceDraft!!.rows.size<200)model.addInvoiceRow()
  val before=model.state.invoiceDraft
  model.invoiceUndoAction()();assertTrue(model.invoiceUndoFull);assertSame(before,model.state.invoiceDraft)
  val old=model.invoiceUndoAction();model.pause();old();assertSame(before,model.state.invoiceDraft)
  assertFalse(model.canUndoInvoiceRow)
 }
 @Test fun undoKeepsPriorAndSubsequentEditsAndSearchSeesOriginalStableId()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("owner",port.value.target,port);advanceUntilIdle()
  val invoice=port.value.invoice!!;val id=invoice.rows.first().rowId
  model.editInvoice(InvoiceAddress("product_code",id),"001")
  val before=model.state.invoiceDraft!!
  model.removeInvoiceRow(id)
  assertTrue(InvoiceRowSearch.matches(invoice,model.state.invoiceDraft!!,"001").isEmpty())
  model.invoiceUndoAction()()
  assertEquals(before,model.state.invoiceDraft)
  assertEquals(id,InvoiceRowSearch.matches(invoice,model.state.invoiceDraft!!,"001").single().rowId)
  assertEquals(1,port.reads);assertEquals(0,port.saves)
 }
}
