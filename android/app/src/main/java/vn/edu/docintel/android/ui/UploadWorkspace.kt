package vn.edu.docintel.android.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.IOException
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.R
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.session.providersFor
import vn.edu.docintel.android.upload.*

@Composable
fun UploadWorkspace(session: SessionViewModel, selection: SelectionViewModel, upload: UploadViewModel, contextEnabled: Boolean = true,
    imageEnabled: Boolean = contextEnabled, onImageAction: (() -> Unit) -> Unit = { it() },
) {
    val resolver = LocalContext.current.contentResolver
    val activity = LocalActivity.current
    LaunchedEffect(session.ownerRevision, selection.selectionRevision) {
        if (upload.bind(session.ownerRevision, selection.selectionRevision)) selection.clear()
    }
    LaunchedEffect(upload.state.issue) {
        if (upload.state.issue == UploadIssue.AUTHENTICATION) session.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) upload.cancel()
    }
    ImageSelectionPanel(selection, imageEnabled, onImageAction)
    val image = (selection.state as? SelectionState.Ready)?.value?.image
    val verified = session.state.verified && session.state.ownerId != null
    DisposableEffect(session.ownerRevision, selection.selectionRevision, session.state.verified, session.state.backend) {
        upload.clearGoogleConsent()
        onDispose { upload.clearGoogleConsent() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { upload.clearGoogleConsent() }
    UploadPanel(
        state = if (verified) upload.state else UploadUiState(),
        contextEnabled = contextEnabled,
        consentOwner = session.ownerRevision,
        consentSelection = selection.selectionRevision,
        googleModel = session.state.backend?.geminiModel,
        localProfile = session.state.backend?.providerMode,
        onGoogleStart = { context ->
            val client = session.productClient()
            if (contextEnabled && client != null && image != null && !session.state.busy &&
                session.state.providersFor(context.kind).google &&
                context.owner == session.ownerRevision && context.selection == selection.selectionRevision &&
                (selection.state as? SelectionState.Ready)?.value?.image === image &&
                context.model == session.state.backend?.geminiModel &&
                UploadAdmission.ready(session.state.backend, context.kind, RecognitionProvider.GOOGLE, image.sizeBytes, image.mimeType)) {
                try {
                    upload.startPreparedGoogle(client, image, context,
                        AndroidUploadGateway(resolver, session.settings.endpoint(BuildConfig.DEBUG), client))
                } catch (_: IOException) { upload.clearGoogleConsent(); session.refresh() }
                catch (_: IllegalArgumentException) { upload.clearGoogleConsent() }
            }
        },
        googleReady = { kind -> verified && image != null && session.state.providersFor(kind).google &&
            UploadAdmission.ready(session.state.backend, kind, RecognitionProvider.GOOGLE, image.sizeBytes, image.mimeType) },
        onGoogleClear = upload::clearGoogleConsent,
        onGooglePrepared = { consent ->
            val client = session.productClient()
            if (client != null && image != null && consent.approve() &&
                session.ownerRevision == consent.context.owner && selection.selectionRevision == consent.context.selection &&
                (selection.state as? SelectionState.Ready)?.value?.image === image &&
                session.state.providersFor(consent.context.kind).google) {
                try { upload.prepareGoogle(GoogleUploadIntent(client.lease(), image, consent)) }
                catch (_: IOException) { consent.revoke(); session.refresh() }
            } else consent.revoke()
        },
        enabled = verified && image != null,
        resumeEnabled = verified && !session.state.busy && session.state.issue == null,
        isDocumentReady = { kind -> session.state.providersFor(kind).local && image != null &&
            UploadAdmission.ready(session.state.backend, kind, RecognitionProvider.LOCAL, image.sizeBytes, image.mimeType) },
        onStart = { kind, origin ->
            val client = session.productClient()
            if (client != null && image != null && session.state.providersFor(kind).local &&
                UploadAdmission.ready(session.state.backend, kind, RecognitionProvider.LOCAL, image.sizeBytes, image.mimeType)) {
                try {
                    val operation = UploadOperation(client.lease(), image, kind, origin)
                    upload.start(operation, AndroidUploadGateway(resolver, session.settings.endpoint(BuildConfig.DEBUG), client))
                } catch (_: IOException) { session.refresh() }
            }
        },
        onRetry = {
            if (session.productClient() != null && !session.state.busy && session.state.issue == null) upload.retry()
        }, onCancel = upload::cancel, onChoiceChanged = upload::clear,
    )
}

@Composable
fun UploadPanel(
    state: UploadUiState, enabled: Boolean,
    onStart: (String, String) -> Unit, onRetry: () -> Unit, onCancel: () -> Unit,
    onChoiceChanged: () -> Unit,
    contextEnabled: Boolean = true,
    isDocumentReady: (String) -> Boolean = { true },
    resumeEnabled: Boolean = enabled,
    consentOwner: Long = 0,
    consentSelection: Long = 0,
    googleModel: String? = null,
    googleReady: (String) -> Boolean = { false },
    onGooglePrepared: (UploadConsent) -> Unit = {},
    onGoogleClear: () -> Unit = {},
    localProfile: String? = null,
    onGoogleStart: (ConsentContext) -> Unit = {},
) {
    var kind by rememberSaveable { mutableStateOf("hoa_don") }
    var origin by rememberSaveable { mutableStateOf("synthetic") }
    var provider by remember(kind, consentOwner, consentSelection) { mutableStateOf(if (state.googleAttempt) RecognitionProvider.GOOGLE else RecognitionProvider.LOCAL) }
    val ready = enabled && isDocumentReady(kind)
    val consentContext = ConsentContext(consentOwner, consentSelection, kind, origin, provider, googleModel)
    // An acknowledged document only needs an authenticated GET, not upload admission.
    val retryReady = if (state.result != null) resumeEnabled else ready
    val googleRetry = provider == RecognitionProvider.GOOGLE && state.result == null && state.canRetry
    val canPrepare = state.phase == UploadPhase.EMPTY || googleRetry
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.upload_title), Modifier.semantics { heading() })
        Text(stringResource(R.string.upload_scope))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(kind == "hoa_don", { if (kind != "hoa_don") { kind = "hoa_don"; onChoiceChanged() } },
                label = { Text(stringResource(R.string.document_invoice)) }, enabled = contextEnabled && !state.busy)
            FilterChip(kind == "don_de_nghi", { if (kind != "don_de_nghi") { kind = "don_de_nghi"; onChoiceChanged() } },
                label = { Text(stringResource(R.string.document_application)) }, enabled = contextEnabled && !state.busy)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(origin == "synthetic", { if (origin != "synthetic") { origin = "synthetic"; onChoiceChanged() } },
                label = { Text(stringResource(R.string.origin_synthetic)) }, enabled = contextEnabled && !state.busy)
            FilterChip(origin == "sample", { if (origin != "sample") { origin = "sample"; onChoiceChanged() } },
                label = { Text(stringResource(R.string.origin_sample)) }, enabled = contextEnabled && !state.busy)
        }
        // The shell locks navigation during this upload; that lock must not revoke its own approval.
        GoogleConsentPanel(consentContext, enabled && googleReady(kind),
            googleModel, onProvider = { provider = it; onChoiceChanged() }, onPrepared = onGooglePrepared,
            choicesEnabled = contextEnabled && !state.busy, onClear = onGoogleClear, localProfile = localProfile,
            preparationEnabled = canPrepare)
        if (provider == RecognitionProvider.GOOGLE && !enabled) Text(stringResource(R.string.google_need_image))
        val prepared = state.pendingGoogle?.consent?.let { it.context == consentContext && it.approve() } == true
        if (prepared) Text(stringResource(R.string.google_prepared))
        if (googleRetry && !prepared) Text(stringResource(R.string.google_retry_consent))
        if (provider == RecognitionProvider.GOOGLE) Button(
            onClick = { onGoogleStart(consentContext) },
            enabled = contextEnabled && enabled && !state.busy && canPrepare && googleReady(kind) && prepared,
        ) { Text(stringResource(R.string.google_submit)) }
        if (provider == RecognitionProvider.LOCAL) Button(onClick = { onStart(kind, origin) }, enabled = contextEnabled && ready && state.phase == UploadPhase.EMPTY) {
            Text(stringResource(R.string.upload_action))
        }
        if (provider == RecognitionProvider.LOCAL && !ready && state.phase == UploadPhase.EMPTY) Text(stringResource(R.string.upload_requirements))
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (state.busy) CircularProgressIndicator()
            val phase = when (state.phase) {
                UploadPhase.EMPTY -> null
                UploadPhase.UPLOADING -> R.string.upload_sending
                UploadPhase.POLLING -> R.string.upload_accepted
                UploadPhase.SUCCEEDED -> R.string.upload_succeeded
                UploadPhase.FAILED -> R.string.upload_failed
                UploadPhase.UNAVAILABLE -> R.string.upload_unavailable
                UploadPhase.PAUSED -> R.string.upload_paused
                UploadPhase.ERROR -> R.string.upload_error
            }
            phase?.let { Text(stringResource(it)) }
            state.issue?.let { Text(stringResource(issueText(it))) }
        }
        if (state.busy) TextButton(onClick = onCancel) { Text(stringResource(R.string.upload_cancel)) }
        if (state.canRetry && !state.busy && !googleRetry) Button(onClick = onRetry, enabled = contextEnabled && retryReady) {
            Text(stringResource(if (state.result == null) R.string.upload_retry else R.string.upload_resume_poll))
        }
        state.result?.let {
            if (state.googleAttempt) RunRecognitionPanel(vn.edu.docintel.android.recognition.RunRecognition.fromDocument(it))
            else LocalRunRecognitionPanel(it)
        }
        if (state.phase == UploadPhase.SUCCEEDED) {
            Text(stringResource(R.string.machine_result_title), Modifier.semantics { heading() })
            Text(stringResource(R.string.machine_result_notice))
            state.result?.machineFields?.forEach { field ->
                val definitions = state.result.payload["definitions"] as? List<*>
                val definition = definitions?.firstOrNull { (it as? Map<*, *>)?.get("field_id") == field.fieldId } as? Map<*, *>
                val label = definition?.get("label") as? String ?: field.fieldId
                val value = when (val value = field.value) {
                    DocumentValue.Missing -> stringResource(R.string.machine_missing)
                    is DocumentValue.Text -> value.text
                    is DocumentValue.Integer -> value.number.toString()
                }
                Text(stringResource(R.string.machine_field, label, value))
            }
        }
    }
}

private fun issueText(issue: UploadIssue) = when (issue) {
    UploadIssue.CONNECTION_UNKNOWN -> R.string.upload_connection_unknown
    UploadIssue.INPUT_CHANGED -> R.string.upload_input_changed
    UploadIssue.INPUT_UNREADABLE -> R.string.upload_input_unreadable
    UploadIssue.AUTHENTICATION, UploadIssue.OWNER_CHANGED -> R.string.upload_authentication
    UploadIssue.NOT_READY -> R.string.upload_not_ready
    UploadIssue.REJECTED -> R.string.upload_rejected
    UploadIssue.TIMEOUT -> R.string.upload_timeout
}
