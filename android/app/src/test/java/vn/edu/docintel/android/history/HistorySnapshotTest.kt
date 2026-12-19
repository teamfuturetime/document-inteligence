package vn.edu.docintel.android.history

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

internal fun historySnapshot(target: HistoryTarget = historyTarget) = HistorySnapshot.fromWire(
    mapOf("runs" to listOf(historyRunWire(target.latestRunId)), "events" to listOf(historyEventWire() + ("run_id" to target.latestRunId))), target)
class HistorySnapshotTest {
    @Test fun latestComesFromDetailIdentityAndMetadataCollectionsAreDefensivelyImmutable() {
        val rows = mutableListOf(historyRunWire("d".repeat(32)), historyRunWire())
        val snapshot = HistorySnapshot.fromWire(mapOf("runs" to rows, "events" to emptyList<Any>()), historyTarget)
        rows.clear()
        assertEquals(2, snapshot.runs.size)
        assertFalse(snapshot.isLatest(snapshot.runs[0])); assertTrue(snapshot.isLatest(snapshot.runs[1]))
        assertThrows(UnsupportedOperationException::class.java) { (snapshot.runs as MutableList).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (snapshot.events as MutableList).add(HistoryEvent.fromWire(historyEventWire())) }
        assertFalse(snapshot.toString().contains(historyTarget.documentId))
    }
    @Test fun emptyHistoryIsValidButDuplicatesMalformedArraysAndExcessiveListsFailClosed() {
        val empty = HistorySnapshot.fromWire(mapOf("runs" to emptyList<Any>(), "events" to emptyList<Any>()), historyTarget)
        assertTrue(empty.runs.isEmpty()); assertTrue(empty.events.isEmpty())
        for (raw in listOf(mapOf("runs" to listOf(historyRunWire(), historyRunWire()), "events" to emptyList<Any>()),
            mapOf("runs" to List(201) { historyRunWire() }, "events" to emptyList<Any>()),
            mapOf("runs" to emptyList<Any>(), "events" to List(1001) { historyEventWire() }), mapOf("runs" to emptyList<Any>()))) {
            assertThrows(IOException::class.java) { HistorySnapshot.fromWire(raw, historyTarget) }
        }
    }
}
