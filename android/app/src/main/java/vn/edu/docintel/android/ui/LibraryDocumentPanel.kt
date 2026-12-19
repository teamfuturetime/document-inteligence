package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.*

/** Status comes from the opened detail, never from an optimistic list-row label. */
@Composable
fun LibraryDocumentPanel(state: LibraryUiState, block: LibraryNavigationBlock?, onReload: () -> Unit, onReturn: () -> Unit) {
    val document = state.selected ?: return
    Column(Modifier.testTag("library-document"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.library_document_title), Modifier.semantics { heading() })
        Text(document.payload["filename"] as? String ?: stringResource(R.string.library_document_fallback))
        Text(stringResource(libraryStatusLabel(document.status)))
        Text(stringResource(when (document.status) {
            "succeeded" -> R.string.library_hint_ready
            "queued", "running" -> R.string.library_hint_pending
            else -> R.string.library_hint_failed
        }))
        TextButton(onClick = onReload, enabled = block == null && !state.opening && state.phase == LibraryPhase.READY) {
            Text(stringResource(R.string.library_reload_document))
        }
        TextButton(onClick = onReturn, enabled = (block == null || block == LibraryNavigationBlock.UNSAVED_REVIEW) && !state.opening) {
            Text(stringResource(R.string.library_return_upload))
        }
    }
}
