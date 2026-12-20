package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceEditorStateTest {
    @After fun reset()=Dispatchers.resetMain()
    private fun port()=ReviewFake(reviewFixture().copy(invoice=InvoiceSnapshot(InvoiceMachine(emptyMap(),emptyList()),null,
        emptyMap(),emptyList(),emptyList(),emptyList(),emptyList())))
    @Test fun tableOnlyEditIsDirtyAndNeverOpensLegacyWrites()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.addInvoiceRow();val row=model.state.invoiceDraft!!.rows.single().rowId
        model.editInvoice(InvoiceAddress("quantity",row),"1.5")
        assertTrue(model.state.dirty);assertFalse(model.state.canSave);assertFalse(model.state.canConfirm)
        model.save();model.confirm();assertNull(model.prepareExport());advanceUntilIdle()
        assertEquals(0,port.saves+port.confirms+port.exports)
        assertTrue(port.value.invoice!!.machine.rows.isEmpty())
    }
    @Test fun pauseRebindKeepsDraftButContextChangeClearsIt()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"),"Local")
        val oldCallback=model.invoiceEditGuard()
        val draft=model.state.invoiceDraft
        model.pause();model.editInvoice(InvoiceAddress("buyer_name"),"stale")
        model.bind("owner",port.value.target,port);advanceUntilIdle()
        assertEquals(draft,model.state.invoiceDraft)
        port.value=port.value.copy(revision=99);model.reload();advanceUntilIdle()
        assertNotEquals(99L,model.state.snapshot!!.revision)
        model.bind("other",port.value.target,port);advanceUntilIdle()
        assertFalse(oldCallback())
        assertNull(model.state.invoiceDraft);assertFalse(model.state.dirty)
    }
    @Test fun historicalAndUnverifiedContextsCannotCreateDraft()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();port.value=port.value.copy(historical=true)
        val model=ReviewViewModel();model.addInvoiceRow();assertFalse(model.state.dirty)
        model.bind("owner",port.value.target,port);advanceUntilIdle();model.addInvoiceRow()
        assertFalse(model.state.dirty)
    }
    @Test fun discardAndRestoreHaveExplicitLocalOnlySemantics()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        val address=InvoiceAddress("buyer_name")
        model.editInvoice(address,null);assertTrue(model.state.dirty)
        model.restoreInvoice(address);assertFalse(model.state.dirty)
        model.addInvoiceRow();model.discard();assertFalse(model.state.dirty)
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
    @Test fun serverSnapshotAdoptionInvalidatesEarlierEditorCallbacks()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        val old=model.invoiceEditGuard();assertTrue(old())
        port.value=port.value.copy(revision=port.value.revision+1)
        model.reload();advanceUntilIdle()
        assertFalse(old());assertTrue(model.invoiceEditGuard()())
        assertFalse(model.state.dirty)
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
    @Test fun revertingOneCellDoesNotHideOtherDirtyRows()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port()
        port.value=port.value.copy(invoice=port.value.invoice!!.copy(edits=InvoiceEdits(mapOf("buyer_name" to InvoiceEdit("server")),emptyList())))
        val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"),"local");model.addInvoiceRow()
        val id=model.state.invoiceDraft!!.rows.single().rowId
        model.editInvoice(InvoiceAddress("buyer_name"),"server")
        assertTrue(model.state.dirty)
        model.removeInvoiceRow(id);assertFalse(model.state.dirty)
        model.restoreInvoice(InvoiceAddress("buyer_name"));assertTrue(model.state.dirty)
        assertFalse(model.state.invoiceDraft!!.header.containsKey("buyer_name"))
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
    @Test fun oversizedEditKeepsPriorDraftAndIdentifiesTheRejectedCell()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=port();val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        val address=InvoiceAddress("buyer_name")
        model.editInvoice(address,"accepted")
        val prior=model.state.invoiceDraft
        model.editInvoice(address,"x".repeat(2049))
        assertEquals(prior,model.state.invoiceDraft)
        assertEquals(address,model.state.invoiceInputError)
        assertEquals(ReviewIssue.INVALID_EDIT,model.state.issue)
        model.editInvoice(address,"valid correction")
        assertNull(model.state.invoiceInputError)
        model.editInvoiceFlat("invoice_number","x".repeat(2049))
        assertEquals(InvoiceAddress("invoice_number"),model.state.invoiceInputError)
        assertTrue(model.state.draft.isEmpty())
        model.discard()
        assertNull(model.state.invoiceInputError);assertNull(model.state.issue)
        assertFalse(model.state.dirty)
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
}
