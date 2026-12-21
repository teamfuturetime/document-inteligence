package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.review.reviewDisplay
import vn.edu.docintel.android.upload.DocumentValue

@Composable
fun ReviewComparisonPanel(compare: ReviewComparison, model: ReviewViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("review-comparison")) {
        Text(stringResource(R.string.review_compare_title), Modifier.semantics { heading() })
        Text(stringResource(R.string.review_compare_identity, compare.original.target.runId, compare.original.revision.toString(), compare.original.status,
            compare.latest.target.runId, compare.latest.revision.toString(), compare.latest.status))
        compare.original.definitions.forEach { field ->
            val id = field.id
            val local = compare.local[id]
            Text(stringResource(R.string.review_compare_field, field.label,
                reviewDisplay(compare.original.effective[id] ?: DocumentValue.Missing),
                local?.let { if (it.isReviewed) reviewDisplay(it.value) else stringResource(R.string.review_restore) } ?: stringResource(R.string.review_unchanged),
                reviewDisplay(compare.latest.effective[id] ?: DocumentValue.Missing)))
        }
        if (compare.latest.invoice != null) {
            Text(stringResource(R.string.invoice_revision_compare_local))
            Text(stringResource(R.string.invoice_revision_compare_replace))
            Column(Modifier.testTag("invoice-comparison-server")) {
                Text(stringResource(R.string.invoice_revision_compare_server), Modifier.semantics { heading() })
                InvoiceDetailPanel(compare.latest, null, null, {}, {})
            }
        }
        Text(stringResource(R.string.review_compare_no_write))
        Button(onClick = { model.keepLocalAfterComparison(compare) }, enabled = compare.sameRun && !model.state.busy, modifier = Modifier.testTag("review-keep-local")) { Text(stringResource(R.string.review_keep_local)) }
        if (!compare.sameRun) Text(stringResource(R.string.review_new_run))
        TextButton(onClick = { model.useServerAfterComparison(compare) }, enabled = !model.state.busy, modifier = Modifier.testTag("review-use-server")) { Text(stringResource(R.string.review_use_server)) }
    }
}
