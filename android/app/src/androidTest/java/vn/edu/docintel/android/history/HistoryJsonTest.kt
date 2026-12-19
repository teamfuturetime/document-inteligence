package vn.edu.docintel.android.history

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

internal fun historyWire(): JSONObject = JSONObject().put("runs", JSONArray()
    .put(JSONObject(wireHistoryRun("d".repeat(32))).put("finished_at", JSONObject.NULL))
    .put(JSONObject(wireHistoryRun()).put("finished_at", JSONObject.NULL)))
    .put("events", JSONArray().put(JSONObject(wireHistoryEvent())))

/** Native Android JsonReader; no backend or OCR is implied by this controlled wire test. */
class HistoryJsonTest {
    @Test fun wireHistoryKeepsTypedMetadataTimezoneAndUnknownActionFallback() {
        val snapshot = HistoryJson.decode(historyWire().toString().toByteArray(), wireHistoryTarget)
        assertEquals(2, snapshot.runs.size); assertFalse(snapshot.isLatest(snapshot.runs.first()))
        assertTrue(snapshot.isLatest(snapshot.runs.last()))
        assertEquals(HistoryAction.OTHER, snapshot.events.single().action)
        assertEquals(3L, snapshot.events.single().revision)
        assertEquals("2026-12-18 00:00:00+07:00", snapshot.runs.last().created.display)
        assertFalse(snapshot.toString().contains("PRIVATE-CHANGES"))
    }
    @Test fun malformedHistoryDuplicateKeysTrailingBytesAndOversizeResponsesAreRejected() {
        val malformed = historyWire().apply { getJSONArray("runs").getJSONObject(0).put("created_at", "2026-12-18T00:00:00") }
        val cases = listOf(malformed.toString().toByteArray(), "{\"runs\":[],\"runs\":[],\"events\":[]}".toByteArray(),
            (historyWire().toString() + "{}").toByteArray(), ByteArray(2_097_153),
            "{\"runs\":[],\"events\":{}}".toByteArray(), byteArrayOf(0xc3.toByte(), 0x28))
        for (raw in cases) assertThrows(IOException::class.java) { HistoryJson.decode(raw, wireHistoryTarget) }
    }
}
