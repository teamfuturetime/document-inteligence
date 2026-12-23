package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.InvoiceAddress

/** Targets carry stable identity; labels announce display position and column, never product code. */
@Composable
internal fun InvoiceCellNavigationControls(rows: List<String>, previous: InvoiceAddress?, next: InvoiceAddress?,
    move: (InvoiceAddress) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("invoice-cell-navigation")) {
        Text(stringResource(R.string.invoice_cell_navigation_order))
        Row(Modifier.fillMaxWidth()) {
            for ((backwards, target) in listOf(true to previous, false to next)) {
                TextButton(onClick = { target?.let(move) }, enabled = target != null,
                    modifier = Modifier.weight(1f).testTag(if (backwards) "invoice-cell-previous" else "invoice-cell-next")) {
                    Text(if (target == null) stringResource(if (backwards) R.string.invoice_cell_previous else R.string.invoice_cell_next)
                        else stringResource(if (backwards) R.string.invoice_cell_previous_target else R.string.invoice_cell_next_target,
                            rows.indexOf(target.rowId) + 1, stringResource(invoiceRowLabels.getValue(target.field))))
                }
            }
        }
    }
}
