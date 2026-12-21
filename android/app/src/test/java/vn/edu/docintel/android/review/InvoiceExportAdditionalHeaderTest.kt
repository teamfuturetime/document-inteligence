package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceMapping
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceExportAdditionalHeaderTest {
    private val base = invoiceExportFixture()
    private val data = invoiceExportData(base)
    @Test fun allSixteenHeaderValuesIncludingNullsAreRequired() {
        InvoiceExportHeader.verifyAdditional(data, base)
        assertEquals(16, requireNotNull(base.invoice).header.size)
        for (key in InvoiceMapping.HEADER) {
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data - key, base) }
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data + (key to "changed"), base) }
        }
    }
    @Test fun invoiceLevelDiscountTaxAndPaymentAreNotDerivedFromRows() {
        for ((key, value) in mapOf("subtotal" to 1L, "discount_amount" to 1L, "tax_rate" to "10",
            "tax_included" to "yes", "cash_received" to 0L, "change_amount" to 0L, "invoice_time" to "09:31")) {
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data + (key to value), base) }
        }
    }
    @Test fun optionalEmptyAndNullRemainDistinctWithoutFallbackToMachine() {
        val invoice = requireNotNull(base.invoice)
        val emptyBuyer = base.copy(invoice = invoice.copy(header = invoice.header + ("buyer_name" to DocumentValue.Text(""))))
        InvoiceExportHeader.verifyAdditional(data + ("buyer_name" to ""), emptyBuyer)
        assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data + ("buyer_name" to null), emptyBuyer) }
        assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data + ("seller_address" to ""), base) }
        val missing = base.copy(invoice = invoice.copy(header = invoice.header - "seller_address"))
        assertThrows(IOException::class.java) { InvoiceExportHeader.verifyAdditional(data, missing) }
    }
}
