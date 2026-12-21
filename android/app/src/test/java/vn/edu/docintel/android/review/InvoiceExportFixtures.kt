package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

/** Controlled persisted domain fixture, not OCR and not client-produced export bytes. */
internal fun invoiceExportFixture(): ReviewSnapshot {
    val header = InvoiceMapping.HEADER.associateWith { DocumentValue.Missing as DocumentValue } + mapOf(
        "buyer_name" to DocumentValue.Text("Người mua 🛒"), "subtotal" to DocumentValue.Integer(0),
        "discount_amount" to DocumentValue.Integer(0), "tax_rate" to DocumentValue.Text("10.00"),
        "tax_included" to DocumentValue.Text("no"), "invoice_time" to DocumentValue.Text("09:30"),
    )
    val rows = listOf("1.50", "2.00").mapIndexed { index, quantity ->
        InvoiceRow((index + 1).toString().repeat(32), index + 1, mapOf(
            "product_code" to DocumentValue.Text("001"), "product_name" to DocumentValue.Text("Hàng thử nghiệm ${index + 1}"),
            "unit" to DocumentValue.Missing, "quantity" to DocumentValue.Text(quantity), "unit_price" to DocumentValue.Integer(0),
            "discount_amount" to DocumentValue.Integer(0), "line_amount" to DocumentValue.Missing,
        ))
    }
    return invoiceRevisionFixture(status = "confirmed").copy(invoice = InvoiceSnapshot(InvoiceMachine(emptyMap(), emptyList()),
        null, header, rows, emptyList(), emptyList(), emptyList()))
}

internal fun exportWire(value: DocumentValue): Any? = when (value) {
    DocumentValue.Missing -> null
    is DocumentValue.Text -> value.text
    is DocumentValue.Integer -> value.number
}

internal fun invoiceExportData(base: ReviewSnapshot): Map<String, Any?> {
    val invoice = requireNotNull(base.invoice)
    return base.effective.mapValues { exportWire(it.value) } + invoice.header.mapValues { exportWire(it.value) } +
        ("items" to invoice.rows.map { row -> row.values.mapValues { exportWire(it.value) } + ("line_no" to row.lineNo.toLong()) })
}
