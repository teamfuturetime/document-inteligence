package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceExportHeaderTest {
    private val base = invoiceRevisionFixture(status = "confirmed")
    private val flat = mapOf<String, Any?>("invoice_number" to "001", "invoice_date" to "2026-12-21",
        "seller_name" to "Synthetic", "total_amount" to 0L, "currency" to "VND")
    @Test fun allFiveSavedFieldsAreRequiredAndComparedExactly() {
        InvoiceExportHeader.verifyFlat(flat, base)
        for (key in flat.keys) {
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyFlat(flat - key, base) }
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyFlat(flat + (key to null), base) }
        }
        for ((key, value) in listOf("invoice_number" to "1", "seller_name" to "Other", "total_amount" to 1L, "currency" to "USD")) {
            assertThrows(IOException::class.java) { InvoiceExportHeader.verifyFlat(flat + (key to value), base) }
        }
    }
    @Test fun onlyRealGregorianDatesIncludingHistoricalLeapRulesAreAccepted() {
        fun verify(date: String) = InvoiceExportHeader.verifyFlat(flat + ("invoice_date" to date),
            base.copy(effective = base.effective + ("invoice_date" to DocumentValue.Text(date))))
        for (date in listOf("0001-01-01", "1500-03-01", "1582-10-10", "2000-02-29", "2024-02-29")) verify(date)
        for (date in listOf("0000-01-01", "1500-02-29", "1900-02-29", "2026-02-29", "2026-13-01", "2026-04-31", "2026-1-01")) {
            assertThrows(IOException::class.java) { verify(date) }
        }
    }
    @Test fun malformedSavedScalarDoesNotBecomeAnExportAuthorization() {
        for ((key, value) in listOf("invoice_number" to "", "seller_name" to " ", "currency" to "USD")) {
            assertThrows(IOException::class.java) {
                InvoiceExportHeader.verifyFlat(flat + (key to value), base.copy(effective = base.effective + (key to DocumentValue.Text(value))))
            }
        }
        assertThrows(IOException::class.java) { InvoiceExportHeader.verifyFlat(flat, base.copy(effective = base.effective - "currency")) }
    }
}
