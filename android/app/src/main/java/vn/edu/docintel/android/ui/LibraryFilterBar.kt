package vn.edu.docintel.android.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.DocumentFilters
import vn.edu.docintel.android.documents.LibraryDocumentType
import vn.edu.docintel.android.documents.LibraryStatus

/** Scrollable groups keep all fixed options reachable on narrow screens and with large fonts. */
@Composable
fun LibraryFilterBar(filters: DocumentFilters, enabled: Boolean = true, onChange: (DocumentFilters) -> Unit) {
    val typeLabel = stringResource(R.string.library_filter_type)
    val statusLabel = stringResource(R.string.library_filter_status)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(typeLabel)
        Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = typeLabel },
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<LibraryDocumentType?>(null) + LibraryDocumentType.entries).forEach { kind ->
                FilterChip(filters.type == kind, { onChange(filters.copy(type = kind)) }, enabled = enabled,
                    modifier = Modifier.testTag("library-filter-type-${kind?.wire ?: "all"}"),
                    label = { Text(stringResource(when (kind) {
                        LibraryDocumentType.INVOICE -> R.string.library_type_invoice
                        LibraryDocumentType.APPLICATION -> R.string.library_type_application
                        null -> R.string.library_filter_all
                    })) })
            }
        }
        Text(statusLabel)
        Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = statusLabel },
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<LibraryStatus?>(null) + LibraryStatus.entries).forEach { status ->
                FilterChip(filters.status == status, { onChange(filters.copy(status = status)) }, enabled = enabled,
                    modifier = Modifier.testTag("library-filter-status-${status?.wire ?: "all"}"),
                    label = { Text(stringResource(status?.let { libraryStatusLabel(it.wire) } ?: R.string.library_filter_all)) })
            }
        }
        if (filters.active) TextButton(onClick = { onChange(DocumentFilters()) }, enabled = enabled,
            modifier = Modifier.testTag("library-filter-clear")) { Text(stringResource(R.string.library_filter_clear)) }
    }
}
