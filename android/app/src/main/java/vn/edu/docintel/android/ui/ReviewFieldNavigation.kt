package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewFieldProgress
import vn.edu.docintel.android.review.ReviewProgress

@Composable
internal fun ReviewFieldNavigation(progress: ReviewProgress, index: Int, onNavigate: (String) -> Unit) {
    val field = progress.fields[index]
    val previous = progress.neighbor(index, -1)
    val next = progress.neighbor(index, 1)
    Row(Modifier.fillMaxWidth()) {
        TextButton(
            onClick = { previous?.id?.let(onNavigate) },
            enabled = previous != null,
            modifier = Modifier.weight(1f).testTag("review-previous-${field.id}"),
        ) { Text(stringResource(R.string.review_field_previous)) }
        TextButton(
            onClick = { next?.id?.let(onNavigate) },
            enabled = next != null,
            modifier = Modifier.weight(1f).testTag("review-next-${field.id}"),
        ) { Text(stringResource(R.string.review_field_next)) }
    }
}

@Composable
internal fun ReviewCheckFieldAction(target: ReviewFieldProgress?, tag: String, onNavigate: (String) -> Unit) {
    TextButton(
        onClick = { target?.id?.let(onNavigate) },
        enabled = target != null,
        modifier = Modifier.testTag(tag),
    ) { Text(stringResource(R.string.review_field_check)) }
}
