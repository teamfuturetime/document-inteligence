package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.review.ReviewViewModel

@Composable
internal fun InvoiceCellEditor(cell: InvoiceDisplayCell, label: String, edits: InvoiceEdits,
    model: ReviewViewModel, focus: androidx.compose.ui.focus.FocusRequester, onSelected: () -> Unit) {
    val address = cell.address
    val mayEdit = model.invoiceEditGuard()
    val viewport = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val overrides = if(address.rowId == null) edits.header else edits.rows.first { it.rowId == address.rowId }.cells
    val edited = overrides.containsKey(address.field)
    val raw = if(edited) overrides.getValue(address.field).reviewedValue else cell.machine?.rawValue
    Column {
        OutlinedTextField(value = raw.orEmpty(), onValueChange = {if(mayEdit()) model.editInvoice(address,it)},
            label = {Text(label)}, enabled = model.state.canEditInvoice,
            modifier = Modifier.testTag("edit-${address.evidenceKey}").focusRequester(focus).bringIntoViewRequester(viewport).onFocusChanged {if(it.isFocused) {onSelected();scope.launch {viewport.bringIntoView()}}})
        Text(stringResource(if(edited && raw == null) R.string.invoice_editor_null else if(edited) R.string.invoice_editor_draft else R.string.invoice_editor_machine))
        TextButton(onClick={if(mayEdit()) model.editInvoice(address,null)}, enabled=model.state.canEditInvoice) {Text(stringResource(R.string.invoice_clear_value, label))}
        TextButton(onClick={if(mayEdit()) model.restoreInvoice(address)}, enabled=model.state.canEditInvoice && edited) {Text(stringResource(R.string.invoice_restore_machine, label))}
    }
}
