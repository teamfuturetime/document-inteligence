package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ExportFailure
import vn.edu.docintel.android.review.ExportFailureReason
import vn.edu.docintel.android.review.ExportPhase

@Composable
internal fun ExportFailureNotice(failure: ExportFailure) {
    Column(Modifier.testTag("review-export-failure").semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(exportFailureMessage(failure)), color = MaterialTheme.colorScheme.error)
        if (failure.fileMayExist) Text(stringResource(R.string.export_file_may_exist), Modifier.testTag("review-export-file-warning"))
    }
}

internal fun exportFailureMessage(failure: ExportFailure): Int = when (failure.phase) {
    ExportPhase.CHOOSER -> R.string.export_chooser_failed
    ExportPhase.POST_WRITE_VERIFY -> when (failure.reason) {
        ExportFailureReason.SNAPSHOT -> R.string.export_after_write_changed
        ExportFailureReason.SESSION -> R.string.export_after_write_session
        ExportFailureReason.CONTRACT -> R.string.export_after_write_contract
        ExportFailureReason.DEADLINE -> R.string.export_after_write_deadline
        else -> R.string.export_after_write_unverified
    }
    ExportPhase.DESTINATION -> when (failure.reason) {
        ExportFailureReason.PERMISSION -> R.string.export_destination_permission
        ExportFailureReason.DEADLINE -> R.string.export_destination_deadline
        ExportFailureReason.SESSION -> R.string.export_destination_session
        else -> R.string.export_destination_io
    }
    ExportPhase.DOWNLOAD -> when (failure.reason) {
        ExportFailureReason.CONTRACT -> R.string.export_contract_failed
        ExportFailureReason.SNAPSHOT -> R.string.export_snapshot_changed
        ExportFailureReason.SESSION -> R.string.export_session_changed
        ExportFailureReason.DEADLINE -> R.string.export_download_deadline
        ExportFailureReason.REJECTED -> R.string.export_download_rejected
        else -> R.string.export_download_failed
    }
}
