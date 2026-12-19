package vn.edu.docintel.android.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.ProductDocument

/** Synchronous rendering gate: effects may not have cleared the previous owner's state yet. */
fun visibleSourceState(model: SourceViewModel, context: SourceContext?, verified: Boolean, resumed: Boolean): SourceUiState =
    if (verified && resumed && context != null && model.isBoundTo(context)) model.state else SourceUiState()

/** Empty/unverified session configuration must not construct a strict SourceContext. */
fun sourceContextOrNull(ownerRevision: Long, backend: String, target: SourceTarget?, verified: Boolean): SourceContext? =
    if (verified && backend.isNotBlank() && target != null) SourceContext(ownerRevision, backend, target) else null

/** Data-only integration point for #188. Call inside its viewer; this function does not render UI. */
@Composable
fun rememberSourceState(
    session: SessionViewModel,
    document: ProductDocument?,
    model: SourceViewModel = viewModel(),
): SourceUiState {
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val verified = session.settings.baseUrl.isNotBlank() && session.state.verified && session.state.ownerId != null
    val mapped = remember(document, verified) { runCatching { if (verified) document?.let(SourceEvidence::fromProduct) else null } }
    val evidence = mapped.getOrNull()
    val context = sourceContextOrNull(session.ownerRevision, session.settings.baseUrl, evidence?.target, verified)
    val paused = model.state.phase == SourcePhase.PAUSED
    LaunchedEffect(context, evidence, verified, resumed, paused) {
        when {
            context == null || evidence == null -> model.clear()
            !verified -> model.clear()
            !resumed -> model.pause()
            else -> session.productClient()?.let { client ->
                model.bind(context, evidence, androidSourceGateway(session.settings.endpoint(BuildConfig.DEBUG), client))
            } ?: model.clear()
        }
    }
    LaunchedEffect(model.state.issue) {
        if (model.state.issue == SourceIssue.AUTHENTICATION) session.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.pause() }
    DisposableEffect(model) { onDispose { model.pause() } }
    if (verified && resumed && mapped.isFailure) return SourceUiState(SourcePhase.ERROR, issue = SourceIssue.INVALID_OR_UNREADABLE)
    return visibleSourceState(model, context, verified, resumed)
}
