package vn.edu.docintel.android.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.documents.LibraryOwner
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.ProductDocument

/** Gate before effects: no frame of another target/owner/backend's history. */
fun visibleHistoryState(model: HistoryViewModel, owner: LibraryOwner, target: HistoryTarget?, verified: Boolean, resumed: Boolean): HistoryUiState =
    if (owner.configured && target != null && verified && resumed && model.isBoundTo(owner, target)) model.state else HistoryUiState()

@Composable
fun rememberHistoryState(session: SessionViewModel, document: ProductDocument?, model: HistoryViewModel): HistoryUiState {
    val owner = LibraryOwner(session.ownerRevision, session.settings.baseUrl)
    val target = document?.let(HistoryTarget::fromDocument)
    val verified = owner.configured && session.state.verified && session.state.ownerId != null
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val paused = model.state.phase == HistoryPhase.PAUSED
    LaunchedEffect(owner, target, verified, resumed, paused) {
        when {
            target == null -> model.clear()
            !verified || !resumed -> if (model.isBoundTo(owner, target)) model.pause() else model.clear()
            else -> session.productClient()?.let { client ->
                model.bind(owner, target, androidHistoryGateway(session.settings.endpoint(BuildConfig.DEBUG), client))
            } ?: model.clear()
        }
    }
    LaunchedEffect(model.state.issue) { if (model.state.issue == HistoryIssue.AUTHENTICATION) session.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.pause() }
    DisposableEffect(model) { onDispose { model.pause() } }
    return visibleHistoryState(model, owner, target, verified, resumed)
}
