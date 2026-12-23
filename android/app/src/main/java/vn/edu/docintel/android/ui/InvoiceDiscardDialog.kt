package vn.edu.docintel.android.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.InvoiceDiscardAction

@Composable
internal fun InvoiceDiscardDialog(action: InvoiceDiscardAction, close: () -> Unit) {
    fun cancel() { action.cancel(); close() }
    AlertDialog(onDismissRequest = ::cancel,
        title = { Text(stringResource(R.string.invoice_discard)) },
        text = { Text(stringResource(R.string.invoice_discard_body)) },
        confirmButton = { TextButton(onClick = { action.confirm(); close() },
            modifier = Modifier.testTag("invoice-discard-confirm")) { Text(stringResource(R.string.invoice_discard_accept)) } },
        dismissButton = { TextButton(onClick = ::cancel,
            modifier = Modifier.testTag("invoice-discard-cancel")) { Text(stringResource(R.string.invoice_discard_cancel)) } })
}
