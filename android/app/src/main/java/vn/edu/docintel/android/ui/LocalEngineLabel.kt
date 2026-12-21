package vn.edu.docintel.android.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.recognition.LocalEngine

@Composable
internal fun localEngineName(engine: LocalEngine): String = stringResource(when (engine) {
    LocalEngine.TESSERACT -> R.string.local_engine_tesseract
    LocalEngine.PADDLEOCR -> R.string.local_engine_paddle
    LocalEngine.UNKNOWN -> R.string.local_engine_unknown
})

/** Current connection profile is configuration, never provenance of a past run. */
@Composable
internal fun LocalEngineProfile(profile: String?) {
    Text(stringResource(R.string.local_engine_profile, localEngineName(LocalEngine.fromMetadata(profile))))
}
