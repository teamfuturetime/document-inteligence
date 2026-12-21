package vn.edu.docintel.android.review

/** Validate an export receipt, never construct one from UI edits. Server bytes stay untouched. */
object ReviewExports {
    fun verify(root: Map<String, Any?>, expected: ReviewSnapshot) {
        val schema = ExportEnvelope.verify(root, expected)
        val data = wireObject(root["data"])
        when (schema) {
            ExportSchema.V1 -> {
                val values = data.mapValues { wireValue(it.value) }
                checkWire(values == expected.effective && values.values.none { it == vn.edu.docintel.android.upload.DocumentValue.Missing })
            }
            ExportSchema.INVOICE_V2 -> {
                checkWire(data.keys == InvoiceExportHeader.flatKeys + vn.edu.docintel.android.invoice.InvoiceMapping.HEADER + "items")
                InvoiceExportHeader.verifyFlat(data, expected)
                InvoiceExportHeader.verifyAdditional(data, expected)
                InvoiceExportRows.verify(data["items"], checkNotNull(expected.invoice).rows)
            }
        }
        ExportProvenance.verify(root["provenance"], expected)
        val timestamp = wireText(root["exported_at"])
        checkWire(ExportDate.valid(timestamp.take(10)))
        vn.edu.docintel.android.history.HistoryTime.parse(timestamp)
    }
}
