package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceFlatDraftTest {
    @After fun reset()=Dispatchers.resetMain()
    private fun invoice()=InvoiceSnapshot(InvoiceMachine(emptyMap(),emptyList()),null,emptyMap(),emptyList(),emptyList(),emptyList(),emptyList())
    @Test fun sharedFieldsKeepRawValuesAndNeverUseLegacyRequests()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=ReviewFake(reviewFixture().copy(invoice=invoice(), definitions=reviewFixture().definitions+ReviewDefinition("invoice_number","Invoice number","text",true), machine=reviewFixture().machine+("invoice_number" to DocumentValue.Text("000")), effective=reviewFixture().effective+("invoice_number" to DocumentValue.Text("000"))));val model=ReviewViewModel()
        model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.editInvoiceFlat("invoice_number","001")
        model.editInvoiceFlat("total_amount","9007199254740991999.123")
        assertEquals(DocumentValue.Text("001"),model.state.draft.getValue("invoice_number").value)
        assertEquals(DocumentValue.Text("9007199254740991999.123"),model.state.draft.getValue("total_amount").value)
        assertTrue(model.state.dirty);assertNull(model.state.invoiceDraft)
        val before=model.state.snapshot;port.value=port.value.copy(revision=2)
        model.reload();advanceUntilIdle();assertEquals(before,model.state.snapshot)
        model.save();model.confirm();assertNull(model.prepareExport())
        assertEquals(0,port.saves+port.confirms+port.exports)
        model.editInvoiceFlat("seller_name",null)
        assertEquals(ReviewDecision(true,DocumentValue.Missing),model.state.draft.getValue("seller_name"))
        model.restoreInvoiceFlat("seller_name")
        assertFalse(model.state.draft["seller_name"]?.isReviewed ?: false)
        model.discard();assertFalse(model.state.dirty)
    }
    @Test fun sharedFieldUnicodeLimitAndHistoricalGuardRemainStrict()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=ReviewFake(reviewFixture().copy(invoice=invoice(), definitions=reviewFixture().definitions+ReviewDefinition("invoice_number","Invoice number","text",true), machine=reviewFixture().machine+("invoice_number" to DocumentValue.Text("000")), effective=reviewFixture().effective+("invoice_number" to DocumentValue.Text("000"))));val model=ReviewViewModel()
        model.bind("owner",port.value.target,port);advanceUntilIdle()
        val text=String(Character.toChars(0x1f600)).repeat(2048)
        model.editInvoiceFlat("seller_name",text)
        model.editInvoiceFlat("seller_name",text+"a")
        assertEquals(ReviewIssue.INVALID_EDIT,model.state.issue)
        assertEquals(DocumentValue.Text(text),model.state.draft.getValue("seller_name").value)
        model.clear();port.value=port.value.copy(historical=true)
        model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.editInvoiceFlat("seller_name","forbidden");model.restoreInvoiceFlat("seller_name")
        assertFalse(model.state.dirty)
    }
}
