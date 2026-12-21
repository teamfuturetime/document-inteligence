package vn.edu.docintel.android.ui

import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.UploadViewModel

/** Never save the intent. A recreated activity keeps its ViewModels but needs a fresh choice. */
@Composable
internal fun rememberDraftExit(
    session: SessionViewModel, review: ReviewViewModel, library: LibraryViewModel,
    selection: SelectionViewModel, upload: UploadViewModel, block: () -> LibraryNavigationBlock?,
): DraftExit {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val owner = session.ownerRevision
    val access = session.state
    val snapshot = review.state.snapshot
    val page = library.state
    val image = selection.selectionRevision
    val result = upload.state.result
    val liveBlock by rememberUpdatedState(block)
    // Match remember's structural keys. Resume can return equal data in new instances.
    // Owner and selection generations still invalidate an equal-looking replacement.
    val guard = remember(lifecycle, owner, access, snapshot, page, image, result) {
        DraftExit(
            current = {
                lifecycle.currentState == Lifecycle.State.RESUMED &&
                    owner == session.ownerRevision && session.state == access &&
                    review.state.snapshot == snapshot && library.state == page && !page.opening &&
                    selection.selectionRevision == image && upload.state.result == result &&
                    (!review.state.dirty || ((review.state.canEdit || review.state.canEditInvoice) && access.verified && access.ownerId != null && !access.busy))
            },
            block = { liveBlock() },
            discard = review::discard,
        )
    }
    DisposableEffect(guard) { onDispose { guard.dispose() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { guard.pending?.let(guard::cancel) }
    DraftBack(guard, block)
    guard.pending?.let { DraftExitDialog(guard, it) }
    return guard
}

@Composable
private fun DraftBack(guard: DraftExit, block: () -> LibraryNavigationBlock?) {
    val owner = LocalLifecycleOwner.current
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return
    val context = LocalContext.current
    val liveBlock by rememberUpdatedState(block)
    // Back can arrive in the same main-loop turn as the first edit, before recomposition.
    DisposableEffect(owner, dispatcher, guard) {
        val callback = object : OnBackPressedCallback(true) {
            private fun forward() {
                isEnabled = false
                try { dispatcher.onBackPressed() } finally { isEnabled = true }
            }

            override fun handleOnBackPressed() {
                val reason = liveBlock()
                if (reason == null) return forward()
                if (reason != LibraryNavigationBlock.UNSAVED_REVIEW) {
                    Toast.makeText(context, libraryBlockLabel(reason), Toast.LENGTH_SHORT).show()
                    return
                }
                guard.request { forward() }
            }
        }
        dispatcher.addCallback(owner, callback)
        onDispose { callback.remove() }
    }
}

@Composable
internal fun DraftExitDialog(guard: DraftExit, request: DraftExit.Request) {
    AlertDialog(
        onDismissRequest = { guard.cancel(request) },
        title = { Text(stringResource(R.string.unsaved_title)) },
        text = { Text(stringResource(R.string.unsaved_message)) },
        dismissButton = {
            TextButton(onClick = { guard.cancel(request) }) { Text(stringResource(R.string.unsaved_continue)) }
        },
        confirmButton = {
            TextButton(onClick = { guard.accept(request) }) { Text(stringResource(R.string.unsaved_leave)) }
        },
    )
}
