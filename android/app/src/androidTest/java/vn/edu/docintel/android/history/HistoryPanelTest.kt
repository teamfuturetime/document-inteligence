package vn.edu.docintel.android.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.HistoryPanel

internal val wireHistoryTarget = HistoryTarget("a".repeat(32), "b".repeat(32), "c".repeat(64))
internal fun wireHistoryRun(id: String = wireHistoryTarget.latestRunId) = mapOf("run_id" to id, "status" to "succeeded",
    "created_at" to "2026-12-18T00:00:00+07:00", "finished_at" to null)
internal fun wireHistoryEvent(action: String = "private-unknown") = mapOf("run_id" to wireHistoryTarget.latestRunId,
    "revision" to 3L, "action" to action, "occurred_at" to "2026-12-18T00:00:00Z", "changes" to mapOf("secret" to "PRIVATE-CHANGES"))

/** Controlled Compose metadata states, distinct from native backend proof. */
class HistoryPanelTest {
    @get:Rule val compose = createComposeRule()
    @Test fun decodedOcrActionsHaveDistinctVietnameseLabelsAndUnknownStaysPrivate() {
        val wire = historyWire().put("events", JSONArray(listOf(
            wireHistoryEvent("processed"), wireHistoryEvent("processing_failed"),
            wireHistoryEvent("interrupted"), wireHistoryEvent("private-unknown"),
        )))
        val snapshot = HistoryJson.decode(wire.toString().toByteArray(), wireHistoryTarget)
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            HistoryPanel(HistoryUiState(wireHistoryTarget, true, HistoryPhase.READY, snapshot), {}, {}, {})
        } } }
        for (label in listOf("Đã xử lý OCR xong", "Xử lý OCR thất bại", "Xử lý OCR bị gián đoạn", "Thao tác khác")) {
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
        compose.onAllNodesWithText("Thao tác khác").assertCountEquals(1)
        for (privateText in listOf("processed", "processing_failed", "interrupted", "private-unknown", "PRIVATE-CHANGES")) {
            compose.onNodeWithText(privateText, substring = true).assertDoesNotExist()
        }
    }
    @Test fun latestMarkerUsesDetailIdAndUnknownActionDoesNotRevealRawChanges() {
        val snapshot = HistorySnapshot.fromWire(mapOf("runs" to listOf(wireHistoryRun("d".repeat(32)), wireHistoryRun()),
            "events" to listOf(wireHistoryEvent())), wireHistoryTarget)
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            HistoryPanel(HistoryUiState(wireHistoryTarget, true, HistoryPhase.READY, snapshot), {}, {}, {})
        } } }
        compose.onNodeWithTag("history-latest-${wireHistoryTarget.latestRunId}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("history-latest-${"d".repeat(32)}").assertDoesNotExist()
        compose.onNodeWithText("Thao tác khác").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Revision: 3").assertExists()
        compose.onNodeWithText("2026-12-18 00:00:00 UTC").assertExists()
        compose.onNodeWithText("PRIVATE-CHANGES", substring = true).assertDoesNotExist()
        compose.onNodeWithText("private-unknown").assertDoesNotExist()
    }
    @Test fun emptyMetadataKeepsExplicitRefreshAndCloseControlsWithoutWrites() {
        var refreshes = 0; var closes = 0
        val snapshot = HistorySnapshot.fromWire(mapOf("runs" to emptyList<Any>(), "events" to emptyList<Any>()), wireHistoryTarget)
        compose.setContent { DocumentIntelligenceTheme {
            HistoryPanel(HistoryUiState(wireHistoryTarget, true, HistoryPhase.READY, snapshot), {}, { closes++ }, { refreshes++ })
        } }
        compose.onNodeWithText("Chưa có lần OCR trong lịch sử.").assertExists()
        compose.onNodeWithText("Chưa có thao tác trong lịch sử.").assertExists()
        compose.onNodeWithTag("history-refresh").performClick()
        compose.onNodeWithTag("history-close").performClick()
        compose.runOnIdle { assertEquals(1, refreshes); assertEquals(1, closes) }
    }
}
