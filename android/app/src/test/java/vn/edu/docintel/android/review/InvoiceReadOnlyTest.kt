package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceReadOnlyTest {
    @Test fun historicalSnapshotCannotUseLegacyActionsEvenWithoutInvoiceTable() {
        val base = reviewFixture().copy(historical = true)
        val changes = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Missing))
        val state = ReviewUiState(snapshot = base, draft = changes, accessVerified = true)
        assertFalse(state.canEdit)
        assertFalse(state.canSave)
        assertFalse(state.canConfirm)
        assertFalse(state.copy(snapshot = base.copy(status = "confirmed"), draft = emptyMap()).canExport)
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(base, changes) }
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.revision(base) }
    }
}
