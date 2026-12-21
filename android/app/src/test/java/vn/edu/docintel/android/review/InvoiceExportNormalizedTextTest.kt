package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceExportNormalizedTextTest {
    private val base = invoiceExportFixture()
    private fun verify(key: String, text: String) {
        val changed = base.copy(effective = base.effective + (key to DocumentValue.Text(text)))
        InvoiceExportHeader.verifyFlat(invoiceExportData(changed), changed)
    }
    @Test fun requiredIdentifiersAndNamesMustAlreadyMatchCanonicalNfcAndWhitespaceRules() {
        for (key in listOf("invoice_number", "seller_name")) {
            for (text in listOf("001", "Hóa đơn thử nghiệm", "Quầy 🛒 01")) verify(key, text)
            for (text in listOf(" Hóa đơn", "Hóa đơn ", "hai  khoảng", "hai\tkhoảng", "e\u0301", "\u0085", "a\u0085b", "a\u001Cb")) {
                assertThrows(IOException::class.java) { verify(key, text) }
            }
        }
    }
    @Test fun optionalTextIsComparedExactlyWithoutApplyingRequiredFieldNormalization() {
        val invoice = requireNotNull(base.invoice)
        val text = "e\u0301  ghi chú"
        val changed = base.copy(invoice = invoice.copy(header = invoice.header + ("buyer_address" to DocumentValue.Text(text))))
        InvoiceExportHeader.verifyAdditional(invoiceExportData(changed), changed)
        assertThrows(IOException::class.java) {
            InvoiceExportHeader.verifyAdditional(invoiceExportData(changed) + ("buyer_address" to "é ghi chú"), changed)
        }
    }
}
