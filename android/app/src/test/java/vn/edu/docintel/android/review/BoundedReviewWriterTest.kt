package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test

class BoundedReviewWriterTest {
    @Test fun exactBudgetAcrossFragmentsIsAcceptedWithoutTruncation() {
        val body = BoundedReviewWriter.body { repeat(64) { append("x".repeat(1024)) } }
        assertEquals(65536, body.size)
        assertTrue(body.all { it == 'x'.code.toByte() })
    }
    @Test fun utf8BytesAndEscapesCountBeforeAnyPartialBodyCanEscape() {
        val emoji = String(Character.toChars(0x1f600))
        assertThrows(ReviewPayloadTooLargeException::class.java) {
            BoundedReviewWriter.body { append("x".repeat(65533)); append(emoji) }
        }
        assertThrows(ReviewPayloadTooLargeException::class.java) {
            BoundedReviewWriter.body { append("x".repeat(65530)); append(ReviewWriteJson.quoted("\n")) }
        }
        assertEquals("{}", String(BoundedReviewWriter.body { append("{}")}))
    }
}
