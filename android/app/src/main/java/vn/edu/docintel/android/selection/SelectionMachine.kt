package vn.edu.docintel.android.selection

sealed interface SelectionState<out T> {
    data object Empty : SelectionState<Nothing>
    data object Reading : SelectionState<Nothing>
    data class Ready<T>(val value: T) : SelectionState<T>
    data class Failed(val issue: ImageIssue) : SelectionState<Nothing>
}

/** UI-thread confined. Never publish work belonging to an older selection. */
class SelectionMachine<T> {
    private var epoch = 0L
    var state: SelectionState<T> = SelectionState.Empty
        private set

    fun begin(): Long {
        epoch += 1
        state = SelectionState.Reading
        return epoch
    }

    fun complete(request: Long, value: T) {
        if (request == epoch) state = SelectionState.Ready(value)
    }

    fun fail(request: Long, issue: ImageIssue) {
        if (request == epoch) state = SelectionState.Failed(issue)
    }

    fun clear() {
        epoch += 1
        state = SelectionState.Empty
    }

    fun cancelPicker() = Unit // A null picker result never replaces a selection.
}
