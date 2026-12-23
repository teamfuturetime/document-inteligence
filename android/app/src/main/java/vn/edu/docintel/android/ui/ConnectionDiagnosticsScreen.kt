package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import vn.edu.docintel.android.R
import vn.edu.docintel.android.session.*

/** Receives only an allowlisted snapshot, never SessionUiState, credentials, URIs or documents. */
@Composable
internal fun ConnectionDiagnosticsScreen(
    snapshot: ConnectionDiagnostics?,
    appVersion: String,
    configured: Boolean,
    checking: Boolean,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    val unknownText = unknown()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(20.dp).testTag("connection-diagnostics"),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.diagnostics_title), style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.diagnostics_privacy))
                    Text(stringResource(when {
                        checking -> R.string.diagnostics_checking
                        snapshot != null -> R.string.diagnostics_verified
                        else -> R.string.diagnostics_unverified
                    }), Modifier.testTag("diagnostics-verification").semantics { liveRegion = LiveRegionMode.Polite })
                    DiagnosticRow(R.string.diagnostics_app_version, appVersion, "app-version")
                    DiagnosticRow(R.string.diagnostics_backend_version, snapshot?.backendVersion ?: unknown(), "backend-version")
                    DiagnosticRow(R.string.diagnostics_profile, snapshot?.profile?.let { profile(it) } ?: unknown(), "profile")
                    DiagnosticRow(R.string.diagnostics_ready, readiness(snapshot?.ready), "ready")
                    DiagnosticRow(R.string.diagnostics_ocr_ready, readiness(snapshot?.ocrReady), "ocr-ready")
                    DiagnosticRow(R.string.diagnostics_schemas, snapshot?.schemas?.let { schemas ->
                        if (schemas.isEmpty()) none() else schemas.sortedBy { it.ordinal }.joinToString("\n") { it.wire ?: unknownText }
                    } ?: unknown(), "schemas")
                    DiagnosticRow(R.string.diagnostics_media, snapshot?.media?.let { media ->
                        if (media.isEmpty()) none() else media.sortedBy { it.ordinal }.joinToString("\n") { it.wire ?: unknownText }
                    } ?: unknown(), "media")
                    DiagnosticRow(R.string.diagnostics_max_bytes, snapshot?.maxUploadBytes?.let {
                        stringResource(R.string.diagnostics_bytes, it.toString())
                    } ?: unknown(), "max-bytes")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onRefresh, enabled = configured && !checking, modifier = Modifier.testTag("diagnostics-refresh")) {
                        Text(stringResource(R.string.diagnostics_refresh))
                    }
                    TextButton(onClick = onClose, modifier = Modifier.testTag("diagnostics-close")) { Text(stringResource(R.string.close_action)) }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: Int, value: String, tag: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        Text(value, Modifier.testTag("diagnostics-$tag"))
    }
}
@Composable private fun unknown() = stringResource(R.string.diagnostics_unknown)
@Composable private fun none() = stringResource(R.string.diagnostics_none)
@Composable private fun readiness(value: Boolean?) = when (value) {
    true -> stringResource(R.string.diagnostics_yes)
    false -> stringResource(R.string.diagnostics_no)
    null -> unknown()
}
@Composable private fun profile(value: DiagnosticProfile) = when (value) {
    DiagnosticProfile.UNCONFIGURED -> stringResource(R.string.diagnostics_unconfigured_profile)
    DiagnosticProfile.FIXTURE -> stringResource(R.string.diagnostics_fixture_profile)
    DiagnosticProfile.TESSERACT -> "Tesseract"
    DiagnosticProfile.PADDLEOCR -> "PaddleOCR"
    DiagnosticProfile.UNKNOWN -> unknown()
}
