package vn.edu.docintel.android.history

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

internal fun historyEventWire(action: String = "review_saved", revision: Long? = 3L): Map<String, Any?> = mapOf(
    "run_id" to historyTarget.latestRunId, "revision" to revision, "action" to action,
    "occurred_at" to "2026-12-18T00:00:00Z", "changes" to mapOf("private" to "PRIVATE-CHANGES"),
)
class HistoryEventTest {
    @Test fun currentOcrActionsSurviveHistoryPayloadWithoutBecomingUnknown() {
        val actions = listOf("processed", "processing_failed", "interrupted")
        val snapshot = HistorySnapshot.fromWire(mapOf(
            "runs" to emptyList<Any>(),
            "events" to (actions + "future_private_action").map { historyEventWire(it, null) },
        ), historyTarget)
        assertEquals(actions + listOf(null), snapshot.events.map { it.action.wire })
        assertEquals(4, snapshot.events.map { HistoryLabels.action(it.action) }.distinct().size)
        assertFalse(snapshot.events.toString().contains("PRIVATE-CHANGES"))
    }
    @Test fun knownActionsNullableRevisionAndUnknownFallbackKeepOnlySafeMetadata() {
        val saved = HistoryEvent.fromWire(historyEventWire())
        assertEquals(HistoryAction.REVIEW_SAVED, saved.action); assertEquals(3L, saved.revision)
        val other = HistoryEvent.fromWire(historyEventWire("<script>PRIVATE-ACTION</script>", null))
        assertEquals(HistoryAction.OTHER, other.action); assertNull(other.revision)
        assertEquals(HistoryAction.OTHER, HistoryEvent.fromWire(historyEventWire("x".repeat(1024))).action)
        assertFalse(other.toString().contains("PRIVATE")); assertFalse(saved.toString().contains("PRIVATE"))
        for (action in HistoryAction.entries.filter { it.wire != null }) {
            assertEquals(action, HistoryEvent.fromWire(historyEventWire(action.wire!!)).action)
        }
    }
    @Test fun missingOrInvalidRevisionAndMalformedEventEnvelopesAreRejected() {
        for (raw in listOf(historyEventWire() - "revision", historyEventWire() + ("revision" to 0L),
            historyEventWire() + ("revision" to 3.0), historyEventWire() + ("changes" to listOf("private")),
            historyEventWire() + ("occurred_at" to "2026-12-18"))) {
            assertThrows(IOException::class.java) { HistoryEvent.fromWire(raw) }
        }
    }
}
