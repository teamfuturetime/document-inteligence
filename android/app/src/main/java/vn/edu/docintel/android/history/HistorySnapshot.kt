package vn.edu.docintel.android.history

import java.io.IOException
import java.util.Collections
import vn.edu.docintel.android.upload.ProductJson

@ConsistentCopyVisibility
data class HistorySnapshot private constructor(val target: HistoryTarget, val runs: List<HistoryRun>, val events: List<HistoryEvent>) {
    fun isLatest(run: HistoryRun) = run.runId == target.latestRunId
    override fun toString() = "HistorySnapshot[content redacted]"
    companion object {
        const val MAX_RUNS = 200
        const val MAX_EVENTS = 1000
        fun fromWire(raw: Any?, target: HistoryTarget): HistorySnapshot {
            val root = historyObject(raw)
            val runRows = root["runs"] as? List<*> ?: throw IOException("Expected history runs")
            val eventRows = root["events"] as? List<*> ?: throw IOException("Expected history events")
            historyCheck(runRows.size <= MAX_RUNS && eventRows.size <= MAX_EVENTS)
            val runs = runRows.map(HistoryRun::fromWire)
            historyCheck(runs.map { it.runId }.distinct().size == runs.size)
            return HistorySnapshot(target, Collections.unmodifiableList(runs),
                Collections.unmodifiableList(eventRows.map(HistoryEvent::fromWire)))
        }
    }
}

object HistoryJson {
    fun decode(raw: ByteArray, target: HistoryTarget) = HistorySnapshot.fromWire(ProductJson.objectResponse(raw), target)
}
