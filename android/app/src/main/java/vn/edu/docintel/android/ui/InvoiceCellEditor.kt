package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.review.ReviewViewModel

@Composable
internal fun InvoiceCellEditor(cell: InvoiceDisplayCell, label: String, edits: InvoiceEdits,
    model: ReviewViewModel, onSelected: () -> Unit) {
    val address = cell.address
    val mayEdit = model.invoiceEditGuard()
    val overrides = if(address.rowId == null) edits.header else edits.rows.first { it.rowId == address.rowId }.cells
    val edited = overrides.containsKey(address.field)
    val raw = if(edited) overrides.getValue(address.field).reviewedValue else cell.machine?.rawValue
    Column {
        OutlinedTextField(value = raw.orEmpty(), onValueChange = {if(mayEdit()) model.editInvoice(address,it)},
            label = {Text(label)}, enabled = model.state.canEditInvoice,
            modifier = Modifier.testTag("edit-${address.evidenceKey}").onFocusChanged {if(it.isFocused) onSelected()})
        Text(stringResource(if(edited && raw == null) R.string.invoice_editor_null else if(edited) R.string.invoice_editor_draft else R.string.invoice_editor_machine))
        TextButton(onClick={if(mayEdit()) model.editInvoice(address,null)}, enabled=model.state.canEditInvoice) {Text(stringResource(R.string.invoice_clear_value, label))}
        TextButton(onClick={if(mayEdit()) model.restoreInvoice(address)}, enabled=model.state.canEditInvoice && edited) {Text(stringResource(R.string.invoice_restore_machine, label))}
    }
}
