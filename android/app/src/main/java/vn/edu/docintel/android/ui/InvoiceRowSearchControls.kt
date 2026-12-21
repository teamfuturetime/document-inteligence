package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import vn.edu.docintel.android.R

/** Search is viewport state only. This component has no editor or network dependency. */
@Composable
internal fun InvoiceRowSearchControls(query: String, count: Int, position: Int, enabled: Boolean,
    change: (String) -> Unit, clear: () -> Unit, move: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("invoice-row-search")) {
        OutlinedTextField(query, change, enabled = enabled, singleLine = true,
            label = { Text(stringResource(R.string.invoice_search_label)) },
            modifier = Modifier.fillMaxWidth().testTag("invoice-search-query"))
        Text(stringResource(R.string.invoice_search_count, count),
            Modifier.testTag("invoice-search-count").semantics { liveRegion = LiveRegionMode.Polite })
        if (position > 0) Text(stringResource(R.string.invoice_search_position, position, count),
            Modifier.testTag("invoice-search-position").semantics { liveRegion = LiveRegionMode.Polite })
        // Separate rows let large fonts wrap without forcing a wide toolbar.
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = { move(true) }, enabled = enabled && count > 0,
                modifier = Modifier.weight(1f).testTag("invoice-search-previous")) { Text(stringResource(R.string.invoice_search_previous)) }
            TextButton(onClick = { move(false) }, enabled = enabled && count > 0,
                modifier = Modifier.weight(1f).testTag("invoice-search-next")) { Text(stringResource(R.string.invoice_search_next)) }
        }
        TextButton(onClick = clear, enabled = enabled && query.isNotEmpty(),
            modifier = Modifier.testTag("invoice-search-clear")) { Text(stringResource(R.string.invoice_search_clear)) }
    }
}
