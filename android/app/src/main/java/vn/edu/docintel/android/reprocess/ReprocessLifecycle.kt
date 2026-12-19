package vn.edu.docintel.android.reprocess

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

fun visibleReprocessState(model: ReprocessViewModel, owner: LibraryOwner, source: ReprocessTarget?, verified: Boolean, resumed: Boolean): ReprocessUiState =
    if (owner.configured && source != null && verified && resumed && !model.paused && model.isBoundTo(owner, source)) model.state else ReprocessUiState()

/** Context lock can precede render effects; it carries no metadata across a hidden frame. */
fun reprocessLocksContext(model: ReprocessViewModel, owner: LibraryOwner, source: ReprocessTarget?): Boolean =
    owner.configured && source != null && model.isBoundTo(owner, source) && model.state.locksContext

/** Only feeds ReviewWorkspace's own gates so pause does not retarget a new-run draft to the old run. */
fun retainedReprocessDocument(model: ReprocessViewModel, owner: LibraryOwner, source: ReprocessTarget?): ProductDocument? =
    if (owner.configured && source != null && model.isBoundTo(owner, source)) model.state.result else null

@Composable
fun rememberReprocessState(session: SessionViewModel, document: ProductDocument?, model: ReprocessViewModel): ReprocessUiState {
    val owner = LibraryOwner(session.ownerRevision, session.settings.baseUrl)
    val source = document?.let(ReprocessTarget::fromDocument)
    val verified = owner.configured && session.state.verified && session.state.ownerId != null
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(owner, source, verified, resumed, model.paused) {
        when {
            source == null -> model.clear()
            !verified || !resumed -> if (model.isBoundTo(owner, source)) model.pause() else model.clear()
            else -> session.productClient()?.let { client ->
                model.bind(owner, document, androidReprocessGateway(session.settings.endpoint(BuildConfig.DEBUG), client))
            } ?: model.clear()
        }
    }
    LaunchedEffect(model.state.issue) { if (model.state.issue == ReprocessIssue.AUTHENTICATION) session.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.pause() }
    DisposableEffect(model) { onDispose { model.pause() } }
    return visibleReprocessState(model, owner, source, verified, resumed)
}
