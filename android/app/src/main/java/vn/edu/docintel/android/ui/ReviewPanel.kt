package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.*

/** Pure UI: mutations only come from explicit buttons and editor changes. */
@Composable
fun ReviewPanel(
    model: ReviewViewModel,
    activeField: String? = null,
    externalFocus: String? = null,
    onExternalFocusHandled: (String) -> Unit = {},
    onFieldSelected: (String) -> Unit = {},
    onExport: () -> Unit,
) {
    val state = model.state
    if (!state.accessVerified) return
    val snapshot = state.snapshot
    var invoiceDiscard by remember { mutableStateOf<InvoiceDiscardAction?>(null) }
    LaunchedEffect(state, invoiceDiscard) {
        if (invoiceDiscard?.isCurrent() == false) invoiceDiscard = null
    }
    invoiceDiscard?.takeIf { it.isCurrent() }?.let { action ->
        InvoiceDiscardDialog(action) { invoiceDiscard = null }
    }
    var confirm by remember(snapshot?.target) { mutableStateOf<ReviewSnapshot?>(null) }
    var pendingFocus by remember(snapshot?.target) { mutableStateOf<String?>(null) }
    var reopen by remember(snapshot?.target) { mutableStateOf<ReviewSnapshot?>(null) }
    var deletion by remember(snapshot?.target) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.review_title), Modifier.semantics { heading() })
        Text(stringResource(R.string.review_privacy))
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (state.busy) { CircularProgressIndicator(); Text(stringResource(R.string.review_working)) }
            state.issue?.let {
                val failure = state.exportFailure
                if (failure != null) ExportFailureNotice(failure)
                else Text(stringResource(issue(it)), color = MaterialTheme.colorScheme.error)
            }
            state.notice?.let { Text(stringResource(notice(it))) }
        }
        TextButton(onClick = model::reload, enabled = !state.busy && !(snapshot?.invoice != null && state.dirty && !state.needsComparison), modifier = Modifier.testTag("review-reload")) { Text(stringResource(R.string.review_reload)) }
        if (snapshot != null) {
            Text(stringResource(R.string.review_identity, snapshot.target.documentId, snapshot.target.runId, snapshot.revision.toString(), snapshot.status))
            Text(stringResource(if (state.dirty) R.string.review_unsaved else R.string.review_persisted))
            if (snapshot.invoice != null) {
                InvoiceDetailPanel(snapshot, activeField, externalFocus, onExternalFocusHandled, onFieldSelected, model)
                TextButton(onClick = { invoiceDiscard = model.invoiceDiscardAction() }, enabled = model.canDiscardInvoice,
                    modifier = Modifier.testTag("invoice-discard")) { Text(stringResource(R.string.invoice_discard)) }
            } else {
                val progress = state.progressFor(snapshot)
                val validationByField = snapshot.validation.groupBy { it.fieldId }
                ReviewProgressSummary(progress)
                ReviewCheckFieldAction(progress.nextToCheck(), "review-check-first") { pendingFocus = it }
                snapshot.definitions.forEachIndexed { index, definition ->
                    val id = definition.id
                    key(snapshot.target, id) {
                        ReviewFieldCard(
                            model, snapshot, definition, progress.fields[index], validationByField[id].orEmpty(),
                            focusRequested = (externalFocus ?: pendingFocus) == id,
                            onFocusHandled = {
                                if (pendingFocus == id) pendingFocus = null
                                if (externalFocus == id) onExternalFocusHandled(id)
                            },
                            active = activeField == id,
                            onSelected = { onFieldSelected(id) },
                            onDelete = { deletion = id },
                        ) {
                            ReviewFieldNavigation(progress, index) { pendingFocus = it }
                            if (progress.total > 1) {
                                ReviewCheckFieldAction(progress.nextToCheck(id), "review-check-$id") { pendingFocus = it }
                            }
                        }
                    }
                }
                val knownFields = progress.fields.mapTo(mutableSetOf()) { it.id }
                snapshot.validation.filterNot { it.fieldId in knownFields }.forEach {
                    Text(stringResource(R.string.review_validation, it.fieldId, it.code), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = model::discard, enabled = state.canEdit && state.dirty, modifier = Modifier.testTag("review-discard")) { Text(stringResource(R.string.review_discard)) }
            }
            state.comparison?.let { ReviewComparisonPanel(it, model) }
            Button(onClick = { if (snapshot.confirmed) reopen = snapshot else model.save(expected = snapshot) }, enabled = state.canSave, modifier = Modifier.testTag("review-save")) { Text(stringResource(R.string.review_save)) }
            Button(onClick = { confirm = snapshot }, enabled = state.canConfirm, modifier = Modifier.testTag("review-confirm")) { Text(stringResource(R.string.review_confirm)) }
            if (snapshot.invoice != null) Text(stringResource(R.string.invoice_export_json))
            Button(onClick = onExport, enabled = state.canExport && !model.hasPendingExport, modifier = Modifier.testTag("review-export")) { Text(stringResource(R.string.review_export)) }
            state.exported?.let { Text(stringResource(R.string.review_export_receipt, it.revision.toString(), it.sizeBytes.toString(), it.sha256)) }
        }
    }
    confirm?.takeIf { it === snapshot }?.let { ticket ->
        ReviewDialog(R.string.review_confirm_title, R.string.review_confirm_body, { confirm = null }) { confirm = null; model.confirm(ticket) }
    }
    reopen?.takeIf { it === snapshot }?.let { ticket ->
        ReviewDialog(R.string.review_reopen_title, R.string.review_reopen_body, { reopen = null }) { reopen = null; model.save(true, ticket) }
    }
    deletion?.let { id -> ReviewDialog(R.string.review_delete, R.string.review_delete_body, { deletion = null }) { deletion = null; model.delete(id) } }
}

@Composable
private fun ReviewDialog(title: Int, body: Int, dismiss: () -> Unit, action: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(title)) }, text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = action, Modifier.testTag("review-dialog-accept")) { Text(stringResource(R.string.review_continue)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.review_cancel)) } })
}

private fun issue(value: ReviewIssue) = when (value) {
    ReviewIssue.CONNECTION -> R.string.review_connection
    ReviewIssue.CONFLICT -> R.string.review_conflict
    ReviewIssue.UNKNOWN_WRITE -> R.string.review_unknown
    ReviewIssue.REJECTED -> R.string.review_rejected
    ReviewIssue.AUTHENTICATION -> R.string.review_auth
    ReviewIssue.INVALID_EDIT -> R.string.review_invalid
    ReviewIssue.PAYLOAD_TOO_LARGE -> R.string.invoice_revision_payload_large
    ReviewIssue.EXPORT_CHANGED -> R.string.review_export_changed
}
private fun notice(value: ReviewNotice) = when (value) {
    ReviewNotice.LOADED -> R.string.review_loaded
    ReviewNotice.SAVED -> R.string.review_saved
    ReviewNotice.CONFIRMED -> R.string.review_confirmed
    ReviewNotice.COMPARED -> R.string.review_compared
    ReviewNotice.EXPORTED -> R.string.review_exported
    ReviewNotice.RUN_UPDATED -> R.string.review_run_updated
}
