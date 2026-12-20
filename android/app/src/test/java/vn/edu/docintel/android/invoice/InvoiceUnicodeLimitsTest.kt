package vn.edu.docintel.android.invoice

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.review.*

class InvoiceUnicodeLimitsTest {
    private val supplementary = String(Character.toChars(0x20000))
    private fun run(raw: String) = mapOf("invoice" to mapOf("header" to mapOf("buyer_name" to mapOf(
        "raw_value" to raw, "normalized_value" to raw, "observation" to "found")),"rows" to emptyList<Any>()))
    private fun review(raw: String) = mapOf("invoice_edits" to mapOf("header" to mapOf("buyer_name" to mapOf(
        "is_reviewed" to true, "reviewed_value" to raw)),"rows" to emptyList<Any>()))
    private fun values() = listOf("A".repeat(2048), supplementary.repeat(1500), supplementary.repeat(2048), "A".repeat(1024)+supplementary.repeat(1024))
    @Test fun rawValueAcceptsBackendCodePointBoundaries() {
        for(value in values()) assertEquals(value,InvoiceMapping.fromWire("hoa_don","succeeded",run(value),null)!!.machine.header.getValue("buyer_name").rawValue)
    }
    @Test fun reviewedValueAcceptsTheSameCodePointBoundaries() {
        for(value in values()) assertEquals(DocumentValue.Text(value),InvoiceMapping.fromWire("hoa_don","succeeded",run("machine"),review(value))!!.header["buyer_name"])
    }
    @Test fun rawAndReviewedValuesOver2048CodepointsAreRejected() {
        for(value in listOf("A".repeat(2049),supplementary.repeat(2049))) {
            assertThrows(IOException::class.java){InvoiceMapping.fromWire("hoa_don","succeeded",run(value),null)}
            assertThrows(IOException::class.java){InvoiceMapping.fromWire("hoa_don","succeeded",run("machine"),review(value))}
        }
    }
    @Test fun persistedReviewAndRequestUseCodepointsButKeepRequestByteBudget() {
        val value=supplementary.repeat(16000)
        assertEquals(DocumentValue.Text(value),wireValue(value))
        val body=ReviewRequests.save(reviewFixture(),mapOf("seller_name" to ReviewDecision(true,DocumentValue.Text(value))))
        assertTrue(body.size<=ReviewRequests.MAX_BYTES)
        for(invalid in listOf("A".repeat(16001),supplementary.repeat(16001))) {
            assertThrows(IOException::class.java){wireValue(invalid)}
            assertThrows(IllegalArgumentException::class.java){ReviewRequests.save(reviewFixture(),mapOf("seller_name" to ReviewDecision(true,DocumentValue.Text(invalid))))}
        }
        // Escaping can exceed the byte budget while code-point count remains valid.
        assertThrows(IllegalArgumentException::class.java){ReviewRequests.save(reviewFixture(),mapOf("seller_name" to ReviewDecision(true,DocumentValue.Text("\u0001".repeat(16000)))))}
    }
}
