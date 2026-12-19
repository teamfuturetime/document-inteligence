package vn.edu.docintel.android.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import vn.edu.docintel.android.documents.LibraryNavigationBlock

/** Owned by one composition. A dialog may only consume its own request, never a later one. */
internal class DraftExit(
    private val current: () -> Boolean,
    private val block: () -> LibraryNavigationBlock?,
    private val discard: () -> Unit,
) {
    class Request(val leave: () -> Unit)
    var pending by mutableStateOf<Request?>(null)
        private set
    private var disposed = false

    fun request(leave: () -> Unit) {
        if (disposed || pending != null || !current()) return
        when (block()) {
            null -> leave()
            LibraryNavigationBlock.UNSAVED_REVIEW -> pending = Request(leave)
            else -> return
        }
    }

    fun cancel(request: Request) {
        if (pending === request) pending = null
    }

    fun accept(request: Request) {
        if (pending !== request) return
        pending = null
        if (!current() || block() != LibraryNavigationBlock.UNSAVED_REVIEW) return
        discard()
        if (block() == null) request.leave()
    }

    fun dispose() {
        disposed = true
        pending = null
    }
}
