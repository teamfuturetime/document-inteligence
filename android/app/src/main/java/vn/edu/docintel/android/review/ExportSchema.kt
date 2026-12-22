package vn.edu.docintel.android.review

/** Version follows the persisted invoice shape, never the selected OCR provider. */
internal enum class ExportSchema(val wire: String) {
    V1("1.0.0"), INVOICE_V2("2.0.0");

    companion object {
        fun forSnapshot(snapshot: ReviewSnapshot): ExportSchema {
            checkWire(!snapshot.historical)
            if (snapshot.invoice == null) return V1
            checkWire(InvoiceReviewRequests.supports(snapshot))
            return INVOICE_V2
        }
    }
}
