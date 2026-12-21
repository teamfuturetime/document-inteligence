package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceSaveAcknowledgementTest {
    private val base = invoiceRevisionFixture(7, "confirmed")
    private val edits = InvoiceDraft.change(InvoiceDraft.initial(base.invoice!!), InvoiceAddress("quantity", base.invoice!!.rows.last().rowId), InvoiceEdit("1.5"))
    private val ack = base.copy(revision = 8, status = "draft", invoice = base.invoice!!.copy(edits = edits))
    @Test fun completeTableAcknowledgementAllowsPersistedValidationErrors() {
        InvoiceReviewAcknowledgement.saved(base, emptyMap(), edits, ack)
        InvoiceReviewAcknowledgement.saved(base, emptyMap(), edits,
            ack.copy(invoice = ack.invoice!!.copy(errors = listOf("Invalid quantity"), warnings = listOf("Totals differ"))))
    }
    @Test fun wrongIdentityRevisionStatusOrMissingInvoiceCannotClearDraft() {
        for (bad in listOf(ack.copy(revision = 7), ack.copy(status = "confirmed"), ack.copy(historical = true),
            ack.copy(target = ack.target.copy(runId = "f".repeat(32))), ack.copy(invoice = null))) {
            assertThrows(IOException::class.java) { InvoiceReviewAcknowledgement.saved(base, emptyMap(), edits, bad) }
        }
    }
    @Test fun droppedReorderedOrChangedRowsAndHeadersAreRejected() {
        val invoice = ack.invoice!!
        for (bad in listOf(edits.copy(header = emptyMap()), edits.copy(rows = edits.rows.reversed()), edits.copy(rows = edits.rows.drop(1)))) {
            assertThrows(IOException::class.java) {
                InvoiceReviewAcknowledgement.saved(base, emptyMap(), edits, ack.copy(invoice = invoice.copy(edits = bad)))
            }
        }
        assertThrows(IOException::class.java) {
            InvoiceReviewAcknowledgement.saved(base, emptyMap(), edits, ack.copy(invoice = invoice.copy(machine = invoice.machine.copy(rows = emptyList()))))
        }
    }
    @Test fun explicitDeletionCannotSilentlyFallBackToMachineInTheAck() {
        val fields = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Missing))
        val deleted = ack.copy(decisions = fields, effective = ack.effective + ("seller_name" to DocumentValue.Missing))
        InvoiceReviewAcknowledgement.saved(base, fields, edits, deleted)
        assertThrows(IOException::class.java) { InvoiceReviewAcknowledgement.saved(base, fields, edits, deleted.copy(effective = base.effective)) }
    }
}
