package vn.edu.docintel.android.invoice

enum class InvoiceCellState { MACHINE, PERSISTED, PERSISTED_NULL, PERSISTED_EMPTY, LOCAL_VALUE, LOCAL_EMPTY, LOCAL_NULL, LOCAL_RESTORE }

/** Per-cell provenance, independent of whether some other row made the draft dirty. */
fun invoiceCellState(base: InvoiceEdits, current: InvoiceEdits, address: InvoiceAddress): InvoiceCellState {
    fun cell(edits: InvoiceEdits): InvoiceEdit? = if(address.rowId == null) edits.header[address.field]
        else edits.rows.firstOrNull {it.rowId == address.rowId}?.cells?.get(address.field)
    val old=cell(base);val now=cell(current)
    if(old==now) return when {
        now==null -> InvoiceCellState.MACHINE
        now.reviewedValue==null -> InvoiceCellState.PERSISTED_NULL
        now.reviewedValue.isEmpty() -> InvoiceCellState.PERSISTED_EMPTY
        else -> InvoiceCellState.PERSISTED
    }
    return when {
        now==null -> InvoiceCellState.LOCAL_RESTORE
        now.reviewedValue==null -> InvoiceCellState.LOCAL_NULL
        now.reviewedValue.isEmpty() -> InvoiceCellState.LOCAL_EMPTY
        else -> InvoiceCellState.LOCAL_VALUE
    }
}
