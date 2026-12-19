package vn.edu.docintel.android.history

/** Unknown actions remain visible under a constant fallback, never server-supplied markup/text. */
enum class HistoryAction(val wire: String?) {
    UPLOADED("uploaded"), REPROCESS_REQUESTED("reprocess_requested"),
    PROCESSED("processed"), PROCESSING_FAILED("processing_failed"), INTERRUPTED("interrupted"), REVIEW_SAVED("review_saved"),
    CONFIRMED("confirmed"), EXPORTED("exported"), OTHER(null);
}

data class HistoryEvent(val runId: String, val revision: Long?, val action: HistoryAction, val occurred: HistoryTime) {
    override fun toString() = "HistoryEvent[action=$action,content redacted]"
    companion object {
        fun fromWire(raw: Any?): HistoryEvent {
            val value = historyObject(raw)
            historyCheck(value.containsKey("revision"))
            val revision = value["revision"]?.let {
                (it as? Long)?.takeIf { number -> number >= 1 } ?: throw java.io.IOException("Invalid history revision")
            }
            val action = value["action"] as? String ?: throw java.io.IOException("Invalid history action")
            historyCheck(value["changes"] is Map<*, *>)
            return HistoryEvent(historyId(value["run_id"]), revision,
                HistoryAction.entries.firstOrNull { it.wire == action } ?: HistoryAction.OTHER,
                HistoryTime.parse(value["occurred_at"]))
        }
    }
}
