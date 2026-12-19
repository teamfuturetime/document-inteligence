package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.*

/** A bounded page inside AppShell's existing scroller; no unbounded nested LazyColumn. */
@Composable
fun LibraryPanel(
    state: LibraryUiState, block: LibraryNavigationBlock?, onRefresh: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit, onFilters: ((DocumentFilters) -> Unit)? = null,
    allowDraftExit: Boolean = false,
    onOpen: (LibrarySummary) -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag("library-panel"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.library_title), Modifier.semantics { heading() })
        onFilters?.let { change -> LibraryFilterBar(state.request.filters,
            enabled = !state.opening && state.phase != LibraryPhase.PAUSED, onChange = change) }
        TextButton(onClick = onRefresh, enabled = state.phase != LibraryPhase.LOADING && !state.opening) {
            Text(stringResource(R.string.library_refresh))
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            when (state.phase) {
                LibraryPhase.LOADING -> { CircularProgressIndicator(); Text(stringResource(R.string.library_loading)) }
                LibraryPhase.EMPTY -> Text(stringResource(R.string.library_not_loaded))
                LibraryPhase.PAUSED -> Text(stringResource(R.string.library_paused))
                else -> Unit
            }
            if (state.opening) { CircularProgressIndicator(); Text(stringResource(R.string.library_opening)) }
            state.issue?.let { Text(stringResource(libraryIssueLabel(it)), color = MaterialTheme.colorScheme.error) }
            block?.let { Text(stringResource(libraryBlockLabel(it))) }
        }
        state.page?.let { page ->
            Text(pluralStringResource(R.plurals.library_total, page.total, page.total))
            if (page.items.isEmpty()) Text(stringResource(
                if (page.request.filters.active) R.string.library_filter_empty else R.string.library_empty))
            page.items.forEach { row ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(row.filename, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.library_row_status,
                            stringResource(if (row.documentType == "hoa_don") R.string.library_type_invoice else R.string.library_type_application),
                            stringResource(libraryStatusLabel(row.status)),
                            stringResource(when (row.reviewStatus) { "confirmed" -> R.string.library_review_confirmed; "draft" -> R.string.library_review_draft; else -> R.string.library_review_none })))
                        if (state.selected?.documentId == row.documentId) Text(stringResource(R.string.library_selected))
                        val openLabel = stringResource(R.string.library_open, row.filename)
                        TextButton(onClick = { onOpen(row) }, enabled = (block == null ||
                            (allowDraftExit && block == LibraryNavigationBlock.UNSAVED_REVIEW &&
                                row.documentId != state.selected?.documentId)) && !state.opening && state.phase == LibraryPhase.READY,
                            modifier = Modifier.testTag("library-open-${row.documentId}").semantics { contentDescription = openLabel }) {
                            Text(openLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPrevious, enabled = page.previous != null && !state.opening && state.phase == LibraryPhase.READY) { Text(stringResource(R.string.library_previous)) }
                TextButton(onClick = onNext, enabled = page.next != null && !state.opening && state.phase == LibraryPhase.READY) { Text(stringResource(R.string.library_next)) }
            }
            val first = if (page.items.isEmpty()) 0 else page.request.offset + 1
            val last = if (page.items.isEmpty()) 0 else minOf(page.total, page.request.offset + page.items.size)
            Text(stringResource(R.string.library_range, first, last, page.total), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

internal fun libraryStatusLabel(status: String) = when (status) {
    "queued" -> R.string.library_queued; "running" -> R.string.library_running; "succeeded" -> R.string.library_succeeded
    "failed" -> R.string.library_failed; else -> R.string.library_unavailable
}
private fun libraryIssueLabel(issue: LibraryIssue) = when (issue) {
    LibraryIssue.AUTHENTICATION -> R.string.library_error_auth; LibraryIssue.TIMEOUT -> R.string.library_error_timeout
    LibraryIssue.LIST_CHANGED -> R.string.library_error_moved
    LibraryIssue.NOT_FOUND -> R.string.library_error_missing; LibraryIssue.NAVIGATION_BLOCKED -> R.string.library_error_navigation
    else -> R.string.library_error_read
}
internal fun libraryBlockLabel(block: LibraryNavigationBlock) = when (block) {
    LibraryNavigationBlock.UNSAVED_REVIEW -> R.string.library_block_unsaved
    LibraryNavigationBlock.REVIEW_BUSY -> R.string.library_block_review
    LibraryNavigationBlock.COMPARISON_REQUIRED -> R.string.library_block_compare
    LibraryNavigationBlock.EXPORT_PENDING -> R.string.library_block_export
    LibraryNavigationBlock.UPLOAD_BUSY -> R.string.library_block_upload
            LibraryNavigationBlock.REPROCESS_PENDING -> R.string.reprocess_context_locked
}
