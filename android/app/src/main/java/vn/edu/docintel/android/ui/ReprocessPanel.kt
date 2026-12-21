package vn.edu.docintel.android.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.reprocess.*

@Composable
fun ReprocessPanel(state: ReprocessUiState, admitted: Boolean, terminal: Boolean, block: LibraryNavigationBlock?,
    onPrepare: () -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit,
    onRecover: () -> Unit, onAdopt: () -> Unit, onCancel: () -> Unit, onGoogleConfirm: (() -> Unit)? = null) {
    if (state.source == null) return
    Column(Modifier.fillMaxWidth().testTag("reprocess-panel"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.reprocess_title), Modifier.semantics { heading() })
        Text(stringResource(R.string.reprocess_explanation))
        if (!admitted) Text(stringResource(R.string.reprocess_not_ready))
        if (!terminal && !state.locksContext) Text(stringResource(R.string.reprocess_pending))
        block?.let { Text(stringResource(when (it) {
            LibraryNavigationBlock.UNSAVED_REVIEW -> R.string.library_block_unsaved
            LibraryNavigationBlock.REVIEW_BUSY -> R.string.library_block_review
            LibraryNavigationBlock.COMPARISON_REQUIRED -> R.string.library_block_compare
            LibraryNavigationBlock.EXPORT_PENDING -> R.string.library_block_export
            LibraryNavigationBlock.UPLOAD_BUSY -> R.string.library_block_upload
            LibraryNavigationBlock.REPROCESS_PENDING -> R.string.reprocess_context_locked
        })) }
        if (!state.locksContext) Button(onPrepare, Modifier.testTag("reprocess-prepare"), enabled = admitted && terminal && block == null) {
            Text(stringResource(R.string.reprocess_prepare))
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            val label = when (state.phase) {
                ReprocessPhase.PREPARING -> R.string.reprocess_preparing
                ReprocessPhase.SUBMITTING -> R.string.reprocess_submitting
                ReprocessPhase.POLLING -> R.string.reprocess_polling
                ReprocessPhase.SUCCEEDED -> R.string.reprocess_succeeded
                ReprocessPhase.FAILED -> R.string.reprocess_failed
                ReprocessPhase.UNAVAILABLE -> R.string.reprocess_unavailable
                ReprocessPhase.RECOVERY_REQUIRED -> R.string.reprocess_uncertain
                ReprocessPhase.COMPARISON -> R.string.reprocess_comparison
                else -> null
            }
            label?.let { Text(stringResource(it)) }
            if (state.busy) CircularProgressIndicator()
            state.issue?.let { Text(stringResource(when (it) {
                ReprocessIssue.AUTHENTICATION -> R.string.library_error_auth
                ReprocessIssue.NOT_READY -> R.string.reprocess_not_ready
                ReprocessIssue.NAVIGATION_BLOCKED -> R.string.reprocess_blocked
                ReprocessIssue.REJECTED -> R.string.reprocess_rejected
                ReprocessIssue.TIMEOUT -> R.string.reprocess_timeout
                ReprocessIssue.CANCELED -> R.string.reprocess_canceled
                ReprocessIssue.UNKNOWN_ACK -> R.string.reprocess_uncertain
                ReprocessIssue.CONFLICT -> R.string.reprocess_conflict
                else -> R.string.reprocess_read_error
            }), color = MaterialTheme.colorScheme.error) }
        }
        state.result?.let {
            Text(stringResource(R.string.reprocess_run, it.runId)); Text(stringResource(libraryStatusLabel(it.status)))
            RunRecognitionPanel(vn.edu.docintel.android.recognition.RunRecognition.fromDocument(it))
        }
        if (state.busy) TextButton(onCancel, Modifier.testTag("reprocess-cancel")) { Text(stringResource(R.string.reprocess_cancel)) }
        if (state.phase in setOf(ReprocessPhase.RECOVERY_REQUIRED, ReprocessPhase.COMPARISON)) {
            TextButton(onRecover, Modifier.testTag("reprocess-recover")) { Text(stringResource(R.string.reprocess_recover)) }
        }
        if (state.phase == ReprocessPhase.COMPARISON) state.comparison?.let {
            Text(stringResource(R.string.reprocess_run, it.runId)); Text(stringResource(libraryStatusLabel(it.status)))
            Button(onAdopt, Modifier.testTag("reprocess-adopt"), enabled = block == null) { Text(stringResource(R.string.reprocess_adopt)) }
        }
    }
    if (state.phase == ReprocessPhase.CONFIRMING) state.ticket?.let { ticket ->
        var googleConsent by remember(ticket) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.reprocess_confirm_title)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.reprocess_confirm_message))
                Text(stringResource(R.string.reprocess_expected, ticket.target.runId))
                if (ticket.requiresGoogleConsent) {
                    Text(stringResource(R.string.reprocess_google_disclosure))
                    androidx.compose.foundation.layout.Row {
                        Checkbox(googleConsent,{googleConsent=it},Modifier.testTag("reprocess-google-consent"))
                        Text(stringResource(R.string.reprocess_google_consent))
                    }
                }
            } },
            confirmButton = { TextButton({ if(ticket.requiresGoogleConsent) { if(googleConsent) onGoogleConfirm?.invoke() } else onConfirm() },
                Modifier.testTag("reprocess-confirm"), enabled = admitted && block == null &&
                    (!ticket.requiresGoogleConsent || googleConsent && onGoogleConfirm != null)) { Text(stringResource(R.string.reprocess_confirm)) } },
            dismissButton = { TextButton(onDismiss, Modifier.testTag("reprocess-dismiss")) { Text(stringResource(R.string.reprocess_dismiss)) } })
    }
}
