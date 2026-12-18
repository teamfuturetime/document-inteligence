package vn.edu.docintel.android.history

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.R

class HistoryLabelsTest {
    @Test fun everyKnownActionAndUnknownFallbackHasAnIndependentLocalLabel() {
        assertEquals(6, HistoryAction.entries.map(HistoryLabels::action).distinct().size)
        assertEquals(R.string.history_action_other, HistoryLabels.action(HistoryEvent.fromWire(historyEventWire("PRIVATE-ACTION")).action))
        assertEquals(R.string.history_action_saved, HistoryLabels.action(HistoryAction.REVIEW_SAVED))
    }
    @Test fun onlyContractRunStatesResolveToStatusLabels() {
        assertEquals(5, listOf("queued", "running", "succeeded", "failed", "unavailable").map(HistoryLabels::status).distinct().size)
        assertThrows(IllegalArgumentException::class.java) { HistoryLabels.status("<private>") }
    }
}
