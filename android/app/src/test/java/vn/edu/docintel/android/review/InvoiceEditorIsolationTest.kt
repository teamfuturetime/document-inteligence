package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceEditorIsolationTest {
    @After fun reset() = Dispatchers.resetMain()

    @Test fun ownerBackendDocumentRunAndInputChangesRetireBothDraftsAndCallbacks() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val original = reviewFixture().copy(invoice = InvoiceSnapshot(
            InvoiceMachine(emptyMap(),emptyList()),null,emptyMap(),emptyList(),emptyList(),emptyList(),emptyList()))
        val contexts = listOf(
            "owner-b" to original.target,
            "backend-b" to original.target,
            "same-owner" to original.target.copy(documentId="e".repeat(32)),
            "same-owner" to original.target.copy(runId="f".repeat(32)),
            "same-owner" to original.target.copy(inputSha256="a".repeat(64)),
        )
        for ((key,target) in contexts) {
            val oldPort=ReviewFake(original);val model=ReviewViewModel()
            model.bind("same-owner",original.target,oldPort);advanceUntilIdle()
            model.editInvoice(InvoiceAddress("buyer_name"),"old owner")
            model.editInvoiceFlat("total_amount","0")
            assertTrue(model.state.dirty)
            val callback=model.invoiceEditGuard()
            val newPort=ReviewFake(original.copy(target=target))
            model.bind(key,target,newPort);advanceUntilIdle()
            assertFalse(callback())
            assertFalse(model.state.dirty)
            assertNull(model.state.invoiceDraft)
            assertTrue(model.state.draft.isEmpty())
            assertEquals(target,model.state.snapshot!!.target)
            assertEquals(0,oldPort.saves+oldPort.confirms+oldPort.exports+newPort.saves+newPort.confirms+newPort.exports)
        }
    }

    @Test fun pausedAndClearedEditorsRejectMutationsAndStaleUiIntents()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=ReviewFake(reviewFixture().copy(invoice=InvoiceSnapshot(
            InvoiceMachine(emptyMap(),emptyList()),null,emptyMap(),emptyList(),emptyList(),emptyList(),emptyList())))
        val model=ReviewViewModel();model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.editInvoice(InvoiceAddress("buyer_name"),"retained")
        model.editInvoiceFlat("total_amount","0")
        val callback=model.invoiceEditGuard();val before=model.state
        model.pause();assertFalse(callback())
        model.addInvoiceRow();model.editInvoiceFlat("total_amount","stale")
        assertEquals(before.invoiceDraft,model.state.invoiceDraft);assertEquals(before.draft,model.state.draft)
        model.clear();assertFalse(callback());model.addInvoiceRow()
        assertFalse(model.state.dirty);assertNull(model.state.snapshot)
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
}
