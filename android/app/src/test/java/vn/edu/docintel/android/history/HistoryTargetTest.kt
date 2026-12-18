package vn.edu.docintel.android.history

import org.junit.Assert.*
import org.junit.Test

internal val historyTarget = HistoryTarget("a".repeat(32), "b".repeat(32), "c".repeat(64))
class HistoryTargetTest {
    @Test fun onlyCanonicalDocumentRunAndInputIdentitiesCanBindHistory() {
        for (invalid in listOf("../history", "https://foreign.invalid", "a".repeat(31), "A".repeat(32))) {
            assertThrows(IllegalArgumentException::class.java) { historyTarget.copy(documentId = invalid) }
            assertThrows(IllegalArgumentException::class.java) { historyTarget.copy(latestRunId = invalid) }
        }
        assertThrows(IllegalArgumentException::class.java) { historyTarget.copy(sha256 = "c".repeat(63)) }
    }
    @Test fun aNewRunOrDocumentIsADifferentContextAndDiagnosticsRedactIds() {
        assertNotEquals(historyTarget, historyTarget.copy(latestRunId = "d".repeat(32)))
        assertNotEquals(historyTarget, historyTarget.copy(documentId = "d".repeat(32)))
        assertFalse(historyTarget.toString().contains(historyTarget.documentId))
    }
}
