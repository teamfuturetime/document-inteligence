package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.InvoiceDraft
import vn.edu.docintel.android.invoice.InvoiceEdits
import vn.edu.docintel.android.upload.DocumentValue

/** Verify persisted identity and raw decisions, never infer success from HTTP 200 alone. */
internal object InvoiceReviewAcknowledgement {
    fun saved(base: ReviewSnapshot, fields: Map<String, ReviewDecision>, edits: InvoiceEdits?, ack: ReviewSnapshot) {
        val original = InvoiceReviewRequests.requireBase(base)
        val invoice = ack.invoice
        val replacement = edits?.takeUnless { it == InvoiceDraft.initial(original) }
        checkWire(!ack.historical && ack.target == base.target && ack.revision == base.revision + 1 && ack.status == "draft")
        checkWire(ack.machine == base.machine && ack.definitions == base.definitions && ack.dataOrigin == base.dataOrigin)
        checkWire(ack.decisions == base.decisions + fields)
        checkWire(invoice != null && invoice.machine == original.machine && invoice.edits == (replacement ?: original.edits))
        checkWire(ack.effective.keys == base.effective.keys)
        base.effective.filterKeys { it !in fields }.forEach { (id, value) -> checkWire(ack.effective[id] == value) }
        fields.forEach { (id, value) ->
            when {
                !value.isReviewed -> checkWire(ack.effective[id] == base.machine[id])
                value.value == DocumentValue.Missing || value.value == DocumentValue.Text("") ->
                    checkWire(ack.effective[id] == DocumentValue.Missing)
            }
        }
    }
    fun confirmed(base: ReviewSnapshot, ack: ReviewSnapshot) {
        val original = InvoiceReviewRequests.requireBase(base)
        val invoice = ack.invoice
        checkWire(!ack.historical && ack.target == base.target && ack.revision == base.revision && ack.confirmed && ack.valid)
        checkWire(ack.machine == base.machine && ack.decisions == base.decisions && ack.effective == base.effective)
        checkWire(ack.definitions == base.definitions && ack.dataOrigin == base.dataOrigin)
        checkWire(invoice != null && invoice.machine == original.machine && invoice.edits == original.edits &&
            invoice.header == original.header && invoice.rows == original.rows)
    }
}
