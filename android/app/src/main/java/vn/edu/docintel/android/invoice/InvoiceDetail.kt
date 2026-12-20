package vn.edu.docintel.android.invoice

import vn.edu.docintel.android.upload.DocumentValue

/** Stable address for evidence selection and a future editor draft. */
data class InvoiceAddress(val field: String, val rowId: String? = null) {
    val evidenceKey: String get() = if (rowId == null) "invoice:${this.field}" else "invoice:$rowId:${this.field}"
}

data class InvoiceDisplayCell(
    val address: InvoiceAddress,
    val machine: InvoiceCell?,
    val effective: DocumentValue?,
    val edit: InvoiceEdit?,
)

fun InvoiceSnapshot.headerCell(field: String) =
    InvoiceDisplayCell(InvoiceAddress(field), machine.header[field], header[field], edits?.header?.get(field))

fun InvoiceSnapshot.rowCells(row: InvoiceRow): List<InvoiceDisplayCell> {
    val original = machine.rows.firstOrNull { it.rowId == row.rowId }
    val edited = edits?.rows?.firstOrNull { it.rowId == row.rowId }
    return InvoiceMapping.COLUMNS.map { field ->
        InvoiceDisplayCell(InvoiceAddress(field, row.rowId), original?.cells?.get(field),
            row.values[field], edited?.cells?.get(field))
    }
}

fun InvoiceDisplayCell.evidenceIds(): List<String> = machine?.evidenceSpanIds.orEmpty()
