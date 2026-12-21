package vn.edu.docintel.android.review

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceDraft

class InvoiceGatewayContractTest {
    @Test fun legacyAdaptersCannotDropInvoiceEditsByImplicitDelegation()=runTest {
        val legacy=ReviewFake(invoiceRevisionFixture())
        try {legacy.saveInvoice(legacy.value,emptyMap(),InvoiceDraft.initial(legacy.value.invoice!!));fail("Typed opt-in required")}
        catch (_:UnsupportedOperationException) {}
        try {legacy.confirmInvoice(legacy.value);fail("Typed opt-in required")}
        catch (_:UnsupportedOperationException) {}
        assertEquals(0,legacy.saves);assertEquals(0,legacy.confirms);assertEquals(0,legacy.exports)
    }
}
