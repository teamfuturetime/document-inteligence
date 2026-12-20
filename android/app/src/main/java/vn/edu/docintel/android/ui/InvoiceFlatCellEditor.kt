package vn.edu.docintel.android.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.upload.DocumentValue

/** The five shared fields stay in ReviewDecision drafts for #224, never legacy requests. */
@Composable
internal fun InvoiceFlatCellEditor(id: String, label: String, model: ReviewViewModel,
    focus: FocusRequester, selected: () -> Unit) {
    val state=model.state;val snapshot=state.snapshot ?: return
    val local=state.draft[id];val decision=local ?: snapshot.decisions[id]
    val value=if(decision?.isReviewed == true) decision.value else snapshot.machine[id]
    val text=when(value) {is DocumentValue.Text->value.text;is DocumentValue.Integer->value.number.toString();else->""}
    val mayEdit=model.invoiceEditGuard()
    InvoiceTextInput(text,label,"edit-invoice-flat:$id",state.canEditInvoice,focus,
        {if(mayEdit())model.editInvoiceFlat(id,it)},selected,
        invalid=state.invoiceInputError == vn.edu.docintel.android.invoice.InvoiceAddress(id))
    Text(stringResource(when {
        local?.isReviewed == false -> R.string.invoice_editor_restore
        local?.value == DocumentValue.Missing -> R.string.invoice_editor_null
        local?.value == DocumentValue.Text("") -> R.string.invoice_editor_empty
        local != null -> R.string.invoice_editor_draft
        decision?.isReviewed == true && decision.value == DocumentValue.Missing -> R.string.invoice_editor_persisted_null
        decision?.isReviewed == true && decision.value == DocumentValue.Text("") -> R.string.invoice_editor_persisted_empty
        decision?.isReviewed == true -> R.string.invoice_editor_persisted
        else -> R.string.invoice_editor_machine
    }))
    TextButton({if(mayEdit())model.editInvoiceFlat(id,null)},enabled=state.canEditInvoice){Text(stringResource(R.string.invoice_clear_value,label))}
    TextButton({if(mayEdit())model.restoreInvoiceFlat(id)},enabled=state.canEditInvoice && decision?.isReviewed==true){Text(stringResource(R.string.invoice_restore_machine,label))}
}
