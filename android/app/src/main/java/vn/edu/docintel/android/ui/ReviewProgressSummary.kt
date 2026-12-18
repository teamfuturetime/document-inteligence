package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewProgress

@Composable
internal fun ReviewProgressSummary(progress: ReviewProgress) {
    val progressLabel = stringResource(R.string.review_progress_label)
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.review_progress_count, progress.reviewed, progress.total),
            Modifier.testTag("review-progress-count"),
        )
        if (progress.total > 0) {
            LinearProgressIndicator(
                progress = { progress.reviewed.toFloat() / progress.total },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = progressLabel },
            )
        }
        Text(
            stringResource(R.string.review_progress_errors, progress.fieldsWithErrors),
            modifier = Modifier.testTag("review-progress-errors"),
            color = if (progress.fieldsWithErrors > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
