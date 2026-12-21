package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

class InvoiceValidationPolicyTest {
    @Test fun invoiceErrorsAndUnknownValidationBlockConfirmationButWarningsDoNot() {
        val base=invoiceRevisionFixture();val invoice=base.invoice!!
        assertTrue(base.valid)
        assertFalse(base.copy(invoice=invoice.copy(errors=listOf("Invalid quantity"))).valid)
        assertFalse(base.copy(invoice=invoice.copy(validationKnown=false)).valid)
        assertFalse(base.copy(validation=listOf(ReviewValidation("currency","INVALID","Invalid currency"))).valid)
        assertTrue(base.copy(invoice=invoice.copy(warnings=listOf("Arithmetic mismatch"))).valid)
        assertTrue(reviewFixture().valid)
    }
    @Test fun wireDecoderDistinguishesMissingValidationFromAnEmptyErrorList() {
        val run=mapOf("invoice" to mapOf("header" to emptyMap<String,Any?>(),"rows" to emptyList<Any>()))
        val review=mapOf("invoice_edits" to mapOf("header" to emptyMap<String,Any?>(),"rows" to emptyList<Any>()))
        assertFalse(InvoiceMapping.fromWire("hoa_don","succeeded",run,review)!!.validationKnown)
        assertFalse(InvoiceMapping.fromWire("hoa_don","succeeded",run,review+("invoice_errors" to null))!!.validationKnown)
        assertTrue(InvoiceMapping.fromWire("hoa_don","succeeded",run,review+("invoice_errors" to emptyList<String>()))!!.validationKnown)
    }
}
