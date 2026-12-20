package vn.edu.docintel.android.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewDefinition
import vn.edu.docintel.android.review.ReviewFieldProgress
import vn.edu.docintel.android.review.ReviewSnapshot
import vn.edu.docintel.android.review.ReviewValidation
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.review.reviewDisplay
import vn.edu.docintel.android.upload.DocumentValue

@Composable
internal fun ReviewFieldCard(
    model: ReviewViewModel,
    snapshot: ReviewSnapshot,
    definition: ReviewDefinition,
    progress: ReviewFieldProgress,
    errors: List<ReviewValidation>,
    focusRequested: Boolean,
    onFocusHandled: () -> Unit,
    onDelete: () -> Unit,
    active: Boolean,
    onSelected: () -> Unit,
    navigation: @Composable () -> Unit,
) {
    val id = definition.id
    val state = model.state
    val persisted = snapshot.decisions[id]
    val local = state.draft[id]
    val value = local?.let { if (it.isReviewed) it.value else snapshot.machine[id] }
        ?: snapshot.effective[id] ?: DocumentValue.Missing
    val progressLabel = stringResource(
        when {
            progress.reviewed && progress.hasError -> R.string.review_field_reviewed_with_error
            progress.reviewed -> R.string.review_field_reviewed
            progress.hasError -> R.string.review_field_unreviewed_with_error
            else -> R.string.review_not_reviewed_plain
        },
    )
    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val destination = Modifier.onFocusChanged { if (it.isFocused) onSelected() }
        .focusRequester(focusRequester).bringIntoViewRequester(bringIntoView)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                definition.label,
                Modifier
                    .then(if (state.canEdit) Modifier else destination.focusable())
                    .testTag("review-field-heading-$id")
                    .semantics { heading(); stateDescription = progressLabel; selected = active },
            )
            Text(stringResource(R.string.review_machine, reviewDisplay(snapshot.machine[id] ?: DocumentValue.Missing)))
            snapshot.confidence[id]?.let { Text(stringResource(R.string.review_confidence, it.score?.toString() ?: "null", it.method)) }
            Text(stringResource(R.string.review_decision, persisted?.let {
                if (it.isReviewed) reviewDisplay(it.value) else stringResource(R.string.review_not_reviewed)
            } ?: stringResource(R.string.review_absent)))
            Text(stringResource(R.string.review_effective, reviewDisplay(snapshot.effective[id] ?: DocumentValue.Missing)))
            if (local != null) Text(stringResource(R.string.review_local,
                if (local.isReviewed) reviewDisplay(local.value) else stringResource(R.string.review_restore)))
            OutlinedTextField(
                value = when (value) {
                    is DocumentValue.Text -> value.text
                    is DocumentValue.Integer -> value.number.toString()
                    DocumentValue.Missing -> ""
                },
                onValueChange = { model.edit(id, it) },
                label = { Text(stringResource(R.string.review_edit, definition.label)) },
                enabled = state.canEdit,
                modifier = Modifier.fillMaxWidth().then(if (state.canEdit) destination else Modifier)
                    .testTag("review-edit-$id"),
            )
            errors.forEach { error ->
                Text(
                    stringResource(R.string.review_field_error_detail, error.message, error.code),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("review-field-error-$id"),
                )
            }
            navigation()
            TextButton(onClick = onDelete, enabled = state.canEdit, modifier = Modifier.testTag("review-null-$id")) {
                Text(stringResource(R.string.review_delete))
            }
            TextButton(onClick = { model.restoreMachine(id) }, enabled = state.canEdit) {
                Text(stringResource(R.string.review_restore))
            }
        }
    }
    LaunchedEffect(focusRequested, state.canEdit) {
        if (focusRequested) {
            focusRequester.requestFocus()
            bringIntoView.bringIntoView()
            onFocusHandled()
        }
    }
}
