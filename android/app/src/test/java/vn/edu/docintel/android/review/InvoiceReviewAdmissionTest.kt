package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceReviewAdmissionTest {
    private val base = invoiceRevisionFixture()
    private val before = InvoiceDraft.initial(base.invoice!!)
    @Test fun malformedRowsAndUnknownKeysFailBeforeSerialization() {
        val bad = listOf(
            before.copy(rows = listOf(before.rows.first(), before.rows.first())),
            before.copy(rows = listOf(InvoiceEditedRow("BAD", emptyMap()))),
            before.copy(rows = listOf(InvoiceEditedRow("a".repeat(32), mapOf("foreign" to InvoiceEdit("x"))))),
            before.copy(header = mapOf("foreign" to InvoiceEdit("x"))),
            before.copy(rows = (0..200).map { InvoiceEditedRow(it.toString(16).padStart(32, '0'), emptyMap()) }),
        )
        for (value in bad) assertThrows(IllegalArgumentException::class.java) {
            InvoiceReviewRequests.save(base, emptyMap(), value)
        }
        assertThrows(IllegalArgumentException::class.java) {
            InvoiceReviewRequests.save(base, mapOf("foreign" to ReviewDecision(true, DocumentValue.Missing)))
        }
    }
    @Test fun codePointLimitsAndStrictUtf8ApplyAtTheRequestBoundary() {
        val emoji = String(Character.toChars(0x1f600))
        val accepted = before.copy(header = mapOf("buyer_name" to InvoiceEdit(emoji.repeat(2048))))
        assertTrue(String(InvoiceReviewRequests.save(base, emptyMap(), accepted)).contains(emoji.repeat(2048)))
        for (bad in listOf(emoji.repeat(2048) + "x", "\uD800")) {
            val value = before.copy(header = mapOf("buyer_name" to InvoiceEdit(bad)))
            assertThrows(IllegalArgumentException::class.java) { InvoiceReviewRequests.save(base, emptyMap(), value) }
        }
        assertThrows(ReviewPayloadTooLargeException::class.java) {
            InvoiceReviewRequests.save(base, emptyMap(), before.copy(header = InvoiceMapping.HEADER.associateWith { InvoiceEdit(emoji.repeat(2048)) }))
        }
    }
    @Test fun historicalAndV1SnapshotsCannotEnterTheTypedWriteProtocol() {
        for (value in listOf(base.copy(historical = true), reviewFixture())) {
            assertThrows(IllegalArgumentException::class.java) {
                InvoiceReviewRequests.save(value, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("x"))))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReviewRequests.save(base, mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("x"))))
        }
    }
}
