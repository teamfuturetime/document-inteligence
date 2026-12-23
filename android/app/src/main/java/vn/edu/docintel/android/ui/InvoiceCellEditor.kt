package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.review.ReviewViewModel

@Composable
internal fun InvoiceCellEditor(cell: InvoiceDisplayCell, label: String, edits: InvoiceEdits,
    model: ReviewViewModel, focus: androidx.compose.ui.focus.FocusRequester, memory: InvoiceInputMemory? = null, onSelected: () -> Unit) {
    val address = cell.address
    val mayEdit = model.invoiceEditGuard()
    val overrides = if(address.rowId == null) edits.header else edits.rows.first { it.rowId == address.rowId }.cells
    val edited = overrides.containsKey(address.field)
    val raw = if(edited) overrides.getValue(address.field).reviewedValue else cell.machine?.rawValue
    Column {
        InvoiceTextInput(raw.orEmpty(),label,"edit-${address.evidenceKey}",model.state.canEditInvoice,focus,
            {if(mayEdit())model.editInvoice(address,it)},onSelected,
            invalid=model.state.invoiceInputError == address, memory=memory)
        val baseline = model.state.snapshot!!.invoice!!.edits ?: InvoiceEdits(emptyMap(), emptyList())
        val provenance = invoiceCellState(baseline, edits, address)
        Text(stringResource(when(provenance) {
            InvoiceCellState.PERSISTED -> R.string.invoice_editor_persisted
            InvoiceCellState.PERSISTED_NULL -> R.string.invoice_editor_persisted_null
            InvoiceCellState.PERSISTED_EMPTY -> R.string.invoice_editor_persisted_empty
            InvoiceCellState.LOCAL_NULL -> R.string.invoice_editor_null
            InvoiceCellState.LOCAL_EMPTY -> R.string.invoice_editor_empty
            InvoiceCellState.LOCAL_RESTORE -> R.string.invoice_editor_restore
            InvoiceCellState.LOCAL_VALUE -> R.string.invoice_editor_draft
            InvoiceCellState.MACHINE -> if(cell.machine == null) R.string.invoice_editor_unset else R.string.invoice_editor_machine
        }))
        TextButton(onClick={if(mayEdit()) model.editInvoice(address,null)}, enabled=model.state.canEditInvoice) {Text(stringResource(R.string.invoice_clear_value, label))}
        TextButton(onClick={if(mayEdit()) model.restoreInvoice(address)}, enabled=model.state.canEditInvoice && edited) {Text(stringResource(R.string.invoice_restore_machine, label))}
    }
}
