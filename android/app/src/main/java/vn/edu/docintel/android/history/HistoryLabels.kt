package vn.edu.docintel.android.history

import vn.edu.docintel.android.R

/** UI uses fixed local labels; unknown server actions are never echoed to the screen. */
object HistoryLabels {
    fun action(value: HistoryAction): Int = when (value) {
        HistoryAction.UPLOADED -> R.string.history_action_uploaded
        HistoryAction.REPROCESS_REQUESTED -> R.string.history_action_reprocess
        HistoryAction.PROCESSED -> R.string.history_action_processed
        HistoryAction.PROCESSING_FAILED -> R.string.history_action_processing_failed
        HistoryAction.INTERRUPTED -> R.string.history_action_interrupted
        HistoryAction.REVIEW_SAVED -> R.string.history_action_saved
        HistoryAction.CONFIRMED -> R.string.history_action_confirmed
        HistoryAction.EXPORTED -> R.string.history_action_exported
        HistoryAction.OTHER -> R.string.history_action_other
    }
    fun status(value: String): Int = when (value) {
        "queued" -> R.string.library_queued; "running" -> R.string.library_running
        "succeeded" -> R.string.library_succeeded; "failed" -> R.string.library_failed
        "unavailable" -> R.string.library_unavailable
        else -> throw IllegalArgumentException("Invalid history run status")
    }
}
