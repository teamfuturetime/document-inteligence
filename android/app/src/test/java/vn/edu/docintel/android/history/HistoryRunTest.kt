package vn.edu.docintel.android.history

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

internal fun historyRunWire(id: String = historyTarget.latestRunId): Map<String, Any?> = mapOf(
    "run_id" to id, "status" to "succeeded", "created_at" to "2026-12-18T14:00:00.123456+07:00",
    "finished_at" to null, "fields" to listOf(mapOf("raw_value" to "PRIVATE-OCR")),
    "metadata" to mapOf("secret" to "PRIVATE-METADATA"),
)
class HistoryRunTest {
    @Test fun runMetadataPreservesTimezoneAndDiscardsOcrFieldsAndProviderMetadata() {
        val run = HistoryRun.fromWire(historyRunWire())
        assertEquals(historyTarget.latestRunId, run.runId); assertNull(run.finished)
        assertEquals("2026-12-18 14:00:00.123456+07:00", run.created.display)
        assertFalse(run.toString().contains("PRIVATE"))
        assertEquals("2024-02-29 00:00:00 UTC", HistoryTime.parse("2024-02-29T00:00:00Z").display)
    }
    @Test fun malformedIdsStatesAndAmbiguousOrImpossibleTimesAreRejected() {
        for (value in listOf(historyRunWire() + ("run_id" to "../old"), historyRunWire() + ("status" to "confirmed"),
            historyRunWire() - "finished_at")) assertThrows(IOException::class.java) { HistoryRun.fromWire(value) }
        for (time in listOf("2026-02-29T00:00:00Z", "2026-12-18T24:00:00Z", "2026-12-18T14:00:00", "now", "2026-12-18T00:00:00+25:00")) {
            assertThrows(IOException::class.java) { HistoryTime.parse(time) }
        }
    }
}
