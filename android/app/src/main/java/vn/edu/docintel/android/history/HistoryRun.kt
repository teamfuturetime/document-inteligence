package vn.edu.docintel.android.history

import java.io.IOException
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

/** Keeps the server's explicit timezone and fractional precision; compatible with API24. */
@ConsistentCopyVisibility
data class HistoryTime private constructor(val wire: String) {
    val display get() = wire.replace('T', ' ').let { if (it.endsWith('Z')) it.dropLast(1) + " UTC" else it }
    override fun toString() = "HistoryTime[redacted]"
    companion object {
        private val shape = Regex("([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2})(?:\\.[0-9]{1,9})?(Z|[+-][0-9]{2}:[0-9]{2})")
        fun parse(raw: Any?): HistoryTime {
            val text = raw as? String ?: throw IOException("Invalid history timestamp")
            val match = shape.matchEntire(text) ?: throw IOException("History timestamp requires timezone")
            val normalized = match.groupValues[1] + match.groupValues[2]
            val position = ParsePosition(0)
            val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).apply { isLenient = false }.parse(normalized, position)
            historyCheck(parsed != null && position.index == normalized.length)
            return HistoryTime(text)
        }
    }
}

data class HistoryRun(val runId: String, val status: String, val created: HistoryTime, val finished: HistoryTime?,
    val recognition: vn.edu.docintel.android.recognition.RunRecognition? = null) {
    override fun toString() = "HistoryRun[status=$status,content redacted]"
    companion object {
        fun fromWire(raw: Any?): HistoryRun {
            val value = historyObject(raw)
            val id = historyId(value["run_id"])
            val status = value["status"] as? String
            historyCheck(status in setOf("queued", "running", "succeeded", "failed", "unavailable"))
            historyCheck(value.containsKey("finished_at"))
            return HistoryRun(id, checkNotNull(status), HistoryTime.parse(value["created_at"]), value["finished_at"]?.let(HistoryTime::parse),
                vn.edu.docintel.android.recognition.RunRecognition.fromWire(value, checkNotNull(status)))
        }
    }
}

internal fun historyCheck(valid: Boolean) { if (!valid) throw IOException("Invalid history contract") }
internal fun historyObject(raw: Any?): Map<*, *> = raw as? Map<*, *> ?: throw IOException("Expected history object")
internal fun historyId(raw: Any?): String = (raw as? String)?.takeIf { HistoryTarget.id.matches(it) } ?: throw IOException("Invalid history run ID")
