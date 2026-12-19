package vn.edu.docintel.android.documents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.ProductDocument

/** Render gate runs before effects; an old page/detail never gets a frame under a new owner. */
fun visibleLibraryState(model: LibraryViewModel, owner: LibraryOwner, verified: Boolean, resumed: Boolean): LibraryUiState =
    if (owner.configured && verified && resumed && model.isBoundTo(owner)) model.state else LibraryUiState()

/** Identity is retained in RAM for ReviewWorkspace's own gates, never rendered directly while hidden. */
fun retainedLibraryDocument(model: LibraryViewModel, owner: LibraryOwner): ProductDocument? =
    if (owner.configured && model.isBoundTo(owner)) model.state.selected else null

@Composable
fun rememberLibraryState(session: SessionViewModel, model: LibraryViewModel): LibraryUiState {
    val owner = LibraryOwner(session.ownerRevision, session.settings.baseUrl)
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val verified = owner.configured && session.state.verified && session.state.ownerId != null
    val paused = model.state.phase == LibraryPhase.PAUSED
    LaunchedEffect(owner, verified, resumed, paused) {
        when {
            !verified || !resumed -> if (model.isBoundTo(owner)) model.pause() else model.clear()
            else -> session.productClient()?.let { client ->
                model.bind(owner, androidLibraryGateway(session.settings.endpoint(BuildConfig.DEBUG), client))
            } ?: model.clear()
        }
    }
    LaunchedEffect(model.state.issue) {
        if (model.state.issue == LibraryIssue.AUTHENTICATION) session.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.pause() }
    DisposableEffect(model) { onDispose { model.pause() } }
    return visibleLibraryState(model, owner, verified, resumed)
}
