package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class ExportSnapshotTest {
    private val base = invoiceExportFixture()
    @Test fun exportAdmissionDoesNotOpenLegacySaveOrConfirmBuilders() {
        assertTrue(ExportSnapshot.eligible(base))
        assertFalse(base.supportsLegacyActions)
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(base, emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.revision(base) }
        assertTrue(ExportSnapshot.eligible(reviewFixture(status = "confirmed")))
        assertFalse(ExportSnapshot.eligible(base.copy(status = "draft")))
        assertFalse(ExportSnapshot.eligible(base.copy(historical = true)))
    }
    @Test fun comparisonIncludesIdentityInvoiceHeaderAndOrderedRows() {
        assertTrue(ExportSnapshot.same(base, base.copy()))
        val invoice = requireNotNull(base.invoice)
        for (changed in listOf(base.copy(revision = 2), base.copy(target = base.target.copy(runId = "a".repeat(32))),
            base.copy(target = base.target.copy(inputSha256 = "f".repeat(64))), base.copy(dataOrigin = "sample"),
            base.copy(effective = base.effective + ("total_amount" to DocumentValue.Integer(1))),
            base.copy(invoice = invoice.copy(header = invoice.header + ("buyer_name" to DocumentValue.Text("other")))),
            base.copy(invoice = invoice.copy(rows = invoice.rows.reversed())), base.copy(invoice = null))) {
            assertFalse(ExportSnapshot.same(base, changed))
            assertEquals(409, assertThrows(ReviewHttpException::class.java) { ExportSnapshot.requireSame(base, changed) }.status)
        }
    }
}
