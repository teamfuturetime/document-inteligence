package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

internal fun reviewFixture(revision: Long = 1, status: String = "draft") = ReviewSnapshot(
    ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"), revision, status,
    listOf(ReviewDefinition("seller_name", "Seller", "text", true), ReviewDefinition("total_amount", "Amount", "integer", true)),
    mapOf("seller_name" to DocumentValue.Text("Machine"), "total_amount" to DocumentValue.Integer(10)),
    emptyMap(), mapOf("seller_name" to DocumentValue.Text("Machine"), "total_amount" to DocumentValue.Integer(10)), emptyList(),
)

class ReviewRequestsTest {
    @Test fun sendsOnlyChangedFieldsWithRevisionAndStatusCas() {
        val body = String(ReviewRequests.save(reviewFixture(4, "confirmed"), mapOf("seller_name" to ReviewDecision(true, DocumentValue.Missing))))
        assertTrue(body.contains("\"expected_revision\":4")); assertTrue(body.contains("\"expected_status\":\"confirmed\""))
        assertTrue(body.contains("\"is_reviewed\":true,\"reviewed_value\":null")); assertFalse(body.contains("total_amount"))
    }
    @Test fun emitsEmptyZeroAndUnreviewedWithoutFallback() {
        val empty = String(ReviewRequests.save(reviewFixture(), mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("")))))
        assertTrue(empty.contains("\"reviewed_value\":\"\""))
        val zero = String(ReviewRequests.save(reviewFixture(), mapOf("total_amount" to ReviewDecision(true, DocumentValue.Integer(0)))))
        assertTrue(zero.contains("\"reviewed_value\":0"))
        val restore = String(ReviewRequests.save(reviewFixture(), mapOf("seller_name" to ReviewDecision(false, DocumentValue.Missing))))
        assertTrue(restore.contains("\"is_reviewed\":false,\"reviewed_value\":null"))
    }
    @Test fun escapesTextAndRejectsMalformedOrOversizedWrites() {
        val body = String(ReviewRequests.save(reviewFixture(), mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("A\"\\\nViệt")))))
        assertTrue(body.contains("A\\\"\\\\\\u000aViệt"))
        for (value in listOf("a".repeat(16001), "\uD800")) assertThrows(IllegalArgumentException::class.java) {
            ReviewRequests.save(reviewFixture(), mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text(value))))
        }
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(reviewFixture(), emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(reviewFixture(), mapOf("foreign" to ReviewDecision(true, DocumentValue.Missing))) }
    }
    @Test fun confirmRequestHasNoDraftOrApprovalFlag() {
        assertEquals("{\"run_id\":\"${"b".repeat(32)}\",\"expected_revision\":2}", String(ReviewRequests.revision(reviewFixture(2))))
    }
}
