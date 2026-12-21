package vn.edu.docintel.android.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.recognition.*
import vn.edu.docintel.android.upload.ProductDocument

/** The new Local hooks must not add a second copy of Google's existing presentation. */
@Composable
internal fun LocalRunRecognitionPanel(document: ProductDocument) {
    val value = RunRecognition.fromDocument(document)
    if (!value.usedGoogle) RunRecognitionPanel(value)
}

@Composable
internal fun RunRecognitionPanel(value: RunRecognition) {
    Text(stringResource(R.string.recognition_provider,value.provider ?: stringResource(R.string.recognition_unknown)))
    if (!value.usedGoogle) {
        value.requestedEngine?.let {
            Text(stringResource(R.string.local_engine_requested, localEngineName(it)))
        }
        if (value.pending) Text(stringResource(R.string.local_engine_pending))
        else value.recordedLocalEngine?.let {
            Text(stringResource(if (value.status == "succeeded") R.string.local_engine_recorded else R.string.local_engine_attempted,
                localEngineName(it)))
            Text(stringResource(R.string.local_engine_version, value.engineVersion ?: stringResource(R.string.local_engine_unknown)))
        }
    }
    value.model?.let { Text(stringResource(if(value.status=="succeeded") R.string.recognition_model else R.string.recognition_attempted_model,it)) }
    value.primaryModel?.let { Text(stringResource(R.string.recognition_primary_model,it)) }
    value.primaryError?.let { Text(stringResource(R.string.recognition_primary_error,it)) }
    if(value.fallbackSucceeded) Text(stringResource(R.string.recognition_fallback_succeeded))
    value.errorCode?.let { Text(stringResource(R.string.recognition_error_code,it)) }
    value.failure?.let { Text(stringResource(when(it) {
        RecognitionFailure.KEY -> R.string.recognition_error_key
        RecognitionFailure.QUOTA -> R.string.recognition_error_quota
        RecognitionFailure.TIMEOUT -> R.string.recognition_error_timeout
        RecognitionFailure.RESPONSE -> R.string.recognition_error_response
        RecognitionFailure.BLOCKED -> R.string.recognition_error_blocked
        RecognitionFailure.CONFIG_CHANGED -> R.string.recognition_error_changed
        RecognitionFailure.CONFIGURATION -> R.string.recognition_error_config
        RecognitionFailure.NETWORK -> R.string.recognition_error_network
        RecognitionFailure.UNAVAILABLE -> R.string.recognition_error_unavailable
        RecognitionFailure.OTHER -> R.string.recognition_error_other
    })) }
}
