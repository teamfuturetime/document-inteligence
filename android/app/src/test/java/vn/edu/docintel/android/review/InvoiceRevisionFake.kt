package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.InvoiceDraft
import vn.edu.docintel.android.invoice.InvoiceEdits
import vn.edu.docintel.android.upload.DocumentValue

/** Controlled CAS gateway; native HTTP tests separately verify backend normalization. */
internal open class InvoiceRevisionFake(value: ReviewSnapshot = invoiceRevisionFixture()) : ReviewFake(value) {
    var invoiceSaves = 0
    var invoiceConfirms = 0
    override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
        invoiceSaves++
        if (base.target != value.target || base.revision != value.revision || base.status != value.status) throw ReviewHttpException(409)
        val invoice = value.invoice!!
        val nextEdits = edits?.takeUnless { it == InvoiceDraft.initial(base.invoice!!) } ?: invoice.edits
        val effective = value.effective.toMutableMap()
        changed.forEach { (id, decision) -> effective[id] = when {
            !decision.isReviewed -> value.machine.getValue(id)
            decision.value == DocumentValue.Text("") -> DocumentValue.Missing
            else -> decision.value
        } }
        value = value.copy(revision = base.revision + 1, status = "draft", decisions = value.decisions + changed,
            effective = effective, invoice = invoice.copy(edits = nextEdits))
        return value
    }
    override suspend fun confirmInvoice(base: ReviewSnapshot): ReviewSnapshot {
        invoiceConfirms++
        if (base.target != value.target || base.revision != value.revision || base.status != value.status) throw ReviewHttpException(409)
        value = value.copy(status = "confirmed")
        return value
    }
}
