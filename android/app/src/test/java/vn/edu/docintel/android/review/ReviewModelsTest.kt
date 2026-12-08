package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class ReviewModelsTest {
    private val text = ReviewDefinition("seller_name", "Seller", "text", true)
    private val integer = ReviewDefinition("total_amount", "Amount", "integer", true)
    @Test fun emptyTextIsNotDeletionOrZero() {
        assertEquals(DocumentValue.Text(""), reviewText(text, "").value)
        assertNotEquals(reviewText(text, ""), ReviewDecision(true, DocumentValue.Missing))
        assertEquals(DocumentValue.Integer(0), reviewText(integer, "0").value)
        assertEquals(DocumentValue.Text(""), reviewText(integer, "").value)
    }
    @Test fun identifiersKeepLeadingZerosAndInvalidNumberRemainsDraftText() {
        assertEquals(DocumentValue.Text("00042"), reviewText(text, "00042").value)
        assertEquals(DocumentValue.Text("invalid"), reviewText(integer, "invalid").value)
        assertEquals(DocumentValue.Text("9999999999999999999999999"), reviewText(integer, "9999999999999999999999999").value)
    }
    @Test fun omittedUnreviewedAndDeletedAreThreeDifferentDecisions() {
        val fields = mapOf("restore" to ReviewDecision(false, DocumentValue.Missing), "delete" to ReviewDecision(true, DocumentValue.Missing))
        assertNull(fields["omitted"])
        assertFalse(fields.getValue("restore").isReviewed)
        assertTrue(fields.getValue("delete").isReviewed)
        assertThrows(IllegalArgumentException::class.java) { ReviewDecision(false, DocumentValue.Text("not allowed")) }
    }
    @Test fun displaysNullEmptyAndZeroWithoutFallback() {
        assertEquals("null", reviewDisplay(DocumentValue.Missing))
        assertEquals("\"\"", reviewDisplay(DocumentValue.Text("")))
        assertEquals("0", reviewDisplay(DocumentValue.Integer(0)))
        assertFalse(ReviewDecision(true, DocumentValue.Text("sensitive-value")).toString().contains("sensitive-value"))
    }
    @Test fun targetAndRevisionGuardsRejectInvalidIdentity() {
        assertThrows(IllegalArgumentException::class.java) { ReviewTarget("bad", "b".repeat(32), "c".repeat(64), "hoa_don") }
    }
}
