package vn.edu.docintel.android.review
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceDiscardTransientTest {
 @After fun reset()=Dispatchers.resetMain()
 @Test fun newInputErrorInvalidatesDialogAndFreshDiscardClearsUndoAndError()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("A",port.value.target,port);advanceUntilIdle()
  model.addInvoiceRow();val id=model.state.invoiceDraft!!.rows.last().rowId
  model.editInvoice(InvoiceAddress("quantity",id),"0");model.removeInvoiceRow(id)
  // Removing a newly added row can return to clean state; create another flat edit.
  model.editInvoiceFlat("invoice_number","001")
  model.editInvoice(InvoiceAddress("buyer_name"),"")
  val old=model.invoiceDiscardAction()!!
  model.editInvoice(InvoiceAddress("buyer_name"),"x".repeat(2049));old.confirm()
  assertNotNull(model.state.invoiceInputError);assertTrue(model.state.dirty)
  assertTrue(model.canUndoInvoiceRow)
  model.invoiceDiscardAction()!!.confirm()
  assertNull(model.state.invoiceInputError);assertFalse(model.state.dirty);assertFalse(model.canUndoInvoiceRow)
  assertNull(model.state.exportFailure);assertNull(model.state.exported)
 }
 @Test fun startingSaveBlocksBothDialogAndDirectDiscardUntilManualRecovery()=runTest {
  Dispatchers.setMain(StandardTestDispatcher(testScheduler))
  val port=ReviewFake(invoiceRevisionFixture());val model=ReviewViewModel()
  model.bind("A",port.value.target,port);advanceUntilIdle()
  model.editInvoice(InvoiceAddress("buyer_name"),"new");val old=model.invoiceDiscardAction()!!
  val draft=model.state.invoiceDraft;model.save()
  assertTrue(model.state.busy);assertNull(model.invoiceDiscardAction());old.confirm();model.discard();assertSame(draft,model.state.invoiceDraft)
  advanceUntilIdle();assertTrue(model.state.needsComparison);assertSame(draft,model.state.invoiceDraft)
 }
}
