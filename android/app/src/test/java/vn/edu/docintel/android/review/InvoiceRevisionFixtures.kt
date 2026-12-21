package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

/** Controlled domain values, not OCR or export JSON. */
internal fun invoiceRevisionFixture(revision: Long = 1, status: String = "draft"): ReviewSnapshot {
    val ids = listOf("d".repeat(32), "e".repeat(32))
    val values = linkedMapOf("invoice_number" to DocumentValue.Text("001"), "invoice_date" to DocumentValue.Text("2026-12-21"),
        "seller_name" to DocumentValue.Text("Synthetic"), "total_amount" to DocumentValue.Integer(0), "currency" to DocumentValue.Text("VND"))
    val edits = InvoiceEdits(mapOf("buyer_name" to InvoiceEdit("Persisted buyer")), ids.map { InvoiceEditedRow(it, emptyMap()) })
    return reviewFixture(revision, status).copy(
        definitions = values.keys.map { ReviewDefinition(it, it, if (it == "total_amount") "integer" else "text", true) },
        machine = values, effective = values,
        invoice = InvoiceSnapshot(InvoiceMachine(emptyMap(), ids.map { InvoiceMachineRow(it, emptyMap()) }), edits,
            mapOf("buyer_name" to DocumentValue.Text("Persisted buyer")), ids.mapIndexed { i, id -> InvoiceRow(id, i + 1, emptyMap()) },
            emptyList(), emptyList(), emptyList()),
    )
}
