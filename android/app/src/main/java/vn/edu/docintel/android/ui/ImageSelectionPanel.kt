package vn.edu.docintel.android.ui

import android.text.format.Formatter

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import vn.edu.docintel.android.R
import vn.edu.docintel.android.selection.ImageIssue
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel

@Composable
fun ImageSelectionPanel(model: SelectionViewModel = viewModel(), enabled: Boolean = true,
    onImageAction: (() -> Unit) -> Unit = { it() },
) {
    val launcher = rememberLauncherForActivityResult(PickVisualMedia(), model::finishPicker)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.revalidate() }
    val state = model.state
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.image_title), modifier = Modifier.semantics { heading() })
        Button(onClick = {
            onImageAction { model.launchPicker { launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } }
        }, enabled = enabled) {
            Text(stringResource(if (state is SelectionState.Ready) R.string.image_replace else R.string.image_pick))
        }
        when (state) {
            SelectionState.Empty -> Text(stringResource(R.string.image_empty))
            SelectionState.Reading -> {
                CircularProgressIndicator()
                Text(stringResource(R.string.image_reading), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            is SelectionState.Failed -> Text(stringResource(issueText(state.issue)), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            is SelectionState.Ready -> {
                Image(
                    bitmap = state.value.bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.image_preview_description),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    contentScale = ContentScale.Fit,
                )
                Text(stringResource(R.string.image_metadata, state.value.image.mimeType, Formatter.formatShortFileSize(LocalContext.current, state.value.image.sizeBytes)))
            }
        }
        if (state != SelectionState.Empty) {
            TextButton(onClick = { onImageAction(model::clear) }, enabled = enabled) { Text(stringResource(R.string.image_clear)) }
        }
    }
}

private fun issueText(issue: ImageIssue): Int = when (issue) {
    ImageIssue.UNSUPPORTED_TYPE -> R.string.image_unsupported
    ImageIssue.INVALID_IMAGE -> R.string.image_invalid
    ImageIssue.EMPTY -> R.string.image_empty_content
    ImageIssue.TOO_LARGE -> R.string.image_too_large
    ImageIssue.TOO_MANY_PIXELS -> R.string.image_too_many_pixels
    ImageIssue.PERMISSION_LOST -> R.string.image_permission_lost
    ImageIssue.UNREADABLE -> R.string.image_unreadable
    ImageIssue.PROVIDER_FAILURE -> R.string.image_provider_failure
}
