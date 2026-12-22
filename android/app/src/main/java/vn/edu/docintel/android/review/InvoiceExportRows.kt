package vn.edu.docintel.android.review

import vn.edu.docintel.android.invoice.InvoiceDraft
import vn.edu.docintel.android.invoice.InvoiceMapping
import vn.edu.docintel.android.invoice.InvoiceRow

internal object InvoiceExportRows {
    private val keys = InvoiceMapping.COLUMNS + "line_no"
    private val money = setOf("unit_price", "discount_amount", "line_amount")

    fun verify(raw: Any?, expected: List<InvoiceRow>) {
        val rows = raw as? List<*> ?: run { checkWire(false); return }
        checkWire(rows.size == expected.size && rows.size <= InvoiceDraft.MAX_ROWS)
        rows.forEachIndexed { index, item ->
            val value = wireObject(item)
            val saved = expected[index]
            checkWire(value.keys == keys && saved.values.keys == InvoiceMapping.COLUMNS)
            checkWire(saved.lineNo == index + 1 && wireLong(value["line_no"]) == (index + 1).toLong())
            for (key in InvoiceMapping.COLUMNS) {
                val kind = when (key) {
                    in money -> ExportScalar.Kind.MONEY
                    "quantity" -> ExportScalar.Kind.DECIMAL
                    else -> ExportScalar.Kind.TEXT
                }
                ExportScalar.verify(value[key], checkNotNull(saved.values[key]), kind)
            }
        }
    }
}
