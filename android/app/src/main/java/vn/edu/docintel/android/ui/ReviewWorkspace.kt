package vn.edu.docintel.android.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.IOException
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.source.SourceViewModel
import vn.edu.docintel.android.source.rememberSourceState
import vn.edu.docintel.android.upload.ProductDocument

@Composable
fun ReviewWorkspace(session: SessionViewModel, document: ProductDocument?, model: ReviewViewModel, enabled: Boolean = true, readsEnabled: Boolean = true) {
    val resolver = LocalContext.current.contentResolver
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resumed = lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val verified = session.state.verified && session.state.ownerId != null
    val target = document?.takeIf { it.status == "succeeded" }?.let { ReviewTarget(it.documentId, it.runId, it.sha256, it.documentType) }
    val historical = document?.payload?.get("is_latest_run") == false
    val ownerRevision = session.ownerRevision
    val backend = session.settings.baseUrl
    val key = "$ownerRevision:$backend:${target?.documentId}:${target?.runId}:${target?.inputSha256}"
    val viewport: SourceViewportModel = viewModel()
    val selection: EvidenceSelectionModel = viewModel()
    // Retention follows identity, not temporary visibility during recreation/pause.
    // Rendering and callbacks below still require a verified RESUMED context.
    val retainedRun = model.state.snapshot?.target?.runId.takeIf { model.isBoundTo(key) } ?: target?.runId
    val visualKey = "$key:$retainedRun"
    SideEffect {
        // ON_RESUME re-verifies the session and temporarily hides ownerId. Only
        // retain an already bound context while that verification is pending.
        val retainingVerification = session.state.configured && session.state.issue == null && model.isBoundTo(key)
        val context = visualKey.takeIf { target != null && (verified || retainingVerification) }
        viewport.bind(context)
        selection.bind(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        model.acceptExportResult(uri?.let { AndroidExportDestination(resolver, it) }, session::refresh)
    }
    // Session verification can finish while STARTED, before the result's following RESUME.
    // Also observe the paused model: stopped composition can coalesce session false -> true.
    LaunchedEffect(key, verified, model.state.accessVerified, resumed, readsEnabled, historical) {
        if (target == null || historical) model.clear()
        else if (!verified || !resumed || !readsEnabled) {
            if (model.isBoundTo(key)) model.pause() else model.clear()
        } else {
            val client = session.productClient()
            if (client != null) try {
                model.bind(key, target, AndroidReviewGateway(session.settings.endpoint(BuildConfig.DEBUG), client, client.lease(), target))
            } catch (_: IOException) { model.clear(); session.refresh() }
        }
    }
    LaunchedEffect(model.state.issue) {
        if (model.state.issue == ReviewIssue.AUTHENTICATION) session.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true) model.pause() }
    // Gate synchronously, before effects: a previous owner's state never gets one frame in the new UI.
    if (enabled && readsEnabled && resumed && verified && target != null && (historical || model.isBoundTo(key))) key(key, historical) {
        val source: SourceViewModel = viewModel()
        val historicalSnapshot = remember(document, historical) {
            if (historical) document?.let { runCatching { ReviewMapping.fromProduct(it) }.getOrNull() } else null
        }
        val snapshot = if (historical) historicalSnapshot else model.state.snapshot
        val shownDocument = snapshot?.sourceDocument ?: document.takeIf { snapshot == null || snapshot.target == target }
        val sourceState = rememberSourceState(session, shownDocument, source)
        var requestedField by remember(visualKey) { mutableStateOf<String?>(null) }
        val activeField = selection.current(visualKey)
        fun contextStillVisible() = session.ownerRevision == ownerRevision && session.settings.baseUrl == backend &&
            session.state.verified && session.state.ownerId != null &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && (historical || model.isBoundTo(key)) && (historical || model.state.snapshot?.target == snapshot?.target)
        SourceImageViewer(
            sourceState, viewport.current(visualKey), { viewport.update(visualKey, it) }, source::retry,
            overlayVisible = selection.visible,
            activeField = activeField,
            toggleOverlay = { if (contextStillVisible()) selection.toggle(visualKey) },
            chooseField = { field ->
                if (contextStillVisible() && (historical || model.state.accessVerified) &&
                    sourceState.evidence?.fields?.containsKey(field) == true &&
                    selection.select(visualKey, field)) {
                    requestedField = field
                }
            },
        )
        if (historical) {
            Text(stringResource(R.string.invoice_v2_history))
            if (historicalSnapshot?.invoice != null) InvoiceDetailPanel(historicalSnapshot, activeField, requestedField,
                { if (requestedField == it) requestedField = null }, { if (contextStillVisible()) selection.select(visualKey, it) })
            else if (historicalSnapshot != null) historicalSnapshot.definitions.forEach { field ->
                historicalSnapshot.effective[field.id]?.let { value ->
                    Text(stringResource(R.string.machine_field, field.label, reviewDisplay(value)))
                }
            } else Text(stringResource(R.string.invoice_v2_missing))
        } else ReviewPanel(
            model, activeField, requestedField,
            onExternalFocusHandled = { if (requestedField == it) requestedField = null },
            onFieldSelected = { if (contextStillVisible()) selection.select(visualKey, it) },
        ) { model.prepareExport()?.let(launcher::launch) }
    }
}
