package vn.edu.docintel.android.ui

import androidx.activity.compose.LocalActivity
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
    val ownerRevision = session.ownerRevision
    val backend = session.settings.baseUrl
    val key = "$ownerRevision:$backend:${target?.documentId}:${target?.runId}:${target?.inputSha256}"
    val viewport: SourceViewportModel = viewModel()
    val selection: EvidenceSelectionModel = viewModel()
    SideEffect {
        val context = key.takeIf { target != null }
        viewport.bind(context)
        selection.bind(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        model.acceptExportResult(uri?.let { AndroidExportDestination(resolver, it) }, session::refresh)
    }
    // Session verification can finish while STARTED, before the result's following RESUME.
    // Also observe the paused model: stopped composition can coalesce session false -> true.
    LaunchedEffect(key, verified, model.state.accessVerified, resumed, readsEnabled) {
        if (target == null) model.clear()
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
    if (enabled && readsEnabled && resumed && verified && target != null && model.isBoundTo(key)) key(key) {
        val source: SourceViewModel = viewModel()
        val sourceState = rememberSourceState(session, document, source)
        var requestedField by remember { mutableStateOf<String?>(null) }
        val activeField = selection.current(key)
        fun contextStillVisible() = session.ownerRevision == ownerRevision && session.settings.baseUrl == backend &&
            session.state.verified && session.state.ownerId != null &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && model.isBoundTo(key)
        SourceImageViewer(
            sourceState, viewport.current(key), { viewport.update(key, it) }, source::retry,
            overlayVisible = selection.visible,
            activeField = activeField,
            toggleOverlay = { if (contextStillVisible()) selection.toggle(key) },
            chooseField = { field ->
                if (contextStillVisible() && model.state.accessVerified &&
                    model.state.snapshot?.definitions?.any { it.id == field } == true &&
                    selection.select(key, field)) {
                    requestedField = field
                }
            },
        )
        ReviewPanel(
            model, activeField, requestedField,
            onExternalFocusHandled = { if (requestedField == it) requestedField = null },
            onFieldSelected = { if (contextStillVisible()) selection.select(key, it) },
        ) { model.prepareExport()?.let(launcher::launch) }
    }
}
