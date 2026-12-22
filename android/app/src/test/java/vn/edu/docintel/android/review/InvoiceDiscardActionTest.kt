package vn.edu.docintel.android.review
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceDiscardActionTest {
 @After fun reset()=Dispatchers.resetMain()
 @Test fun flatTableAndCombinedDiscardPreservePersistedOverridesAndRevision()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  for(status in listOf("draft","confirmed")) for(kind in 0..2) {
   val port=ReviewFake(invoiceRevisionFixture(status=status));val model=ReviewViewModel()
   model.bind("A",port.value.target,port);advanceUntilIdle()
   assertNull(model.invoiceDiscardAction())
   if(kind!=1)model.editInvoiceFlat("invoice_number","0")
   if(kind!=0){val id=port.value.invoice!!.rows.first().rowId;model.editInvoice(InvoiceAddress("product_code",id),"");model.removeInvoiceRow(id)}
   val before=model.state;val cancel=model.invoiceDiscardAction()!!;cancel.cancel();cancel.confirm();assertSame(before,model.state)
   val action=model.invoiceDiscardAction()!!;val generation=model.invoiceSearchGeneration;action.confirm();action.confirm()
   assertFalse(model.state.dirty);assertNull(model.state.invoiceInputError);assertFalse(model.canUndoInvoiceRow)
   assertTrue(model.invoiceSearchGeneration>generation);assertSame(before.snapshot,model.state.snapshot)
   assertEquals(port.value.invoice!!.edits,model.state.snapshot!!.invoice!!.edits)
   assertNull(model.state.exported);assertEquals(1,port.reads);assertEquals(0,port.saves);assertEquals(0,port.confirms);assertEquals(0,port.exports)
  }
 }
 @Test fun staleEditPauseOwnerAndUnknownWriteCannotDiscardNewState()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("A",port.value.target,port);advanceUntilIdle()
  model.editInvoice(InvoiceAddress("buyer_name"),null);val old=model.invoiceDiscardAction()!!
  model.editInvoice(InvoiceAddress("buyer_name"),"0");old.confirm();assertTrue(model.state.dirty)
  val paused=model.invoiceDiscardAction()!!;model.pause();paused.confirm();assertTrue(model.state.dirty)
  model.bind("B",port.value.target,port);advanceUntilIdle();assertFalse(model.state.dirty)
  model.editInvoice(InvoiceAddress("buyer_name"),"new");old.confirm();assertTrue(model.state.dirty)
  // Default controlled port refuses typed writes, producing uncertain-write recovery.
  model.save();advanceUntilIdle();assertTrue(model.state.needsComparison)
  assertNull(model.invoiceDiscardAction());val draft=model.state.invoiceDraft;model.discard();assertSame(draft,model.state.invoiceDraft)
  model.reload();advanceUntilIdle();val comparison=model.state.comparison!!
  assertNull(model.invoiceDiscardAction());model.useServerAfterComparison(comparison);assertFalse(model.state.dirty)
 }
}
