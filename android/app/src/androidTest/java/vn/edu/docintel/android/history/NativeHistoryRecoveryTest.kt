package vn.edu.docintel.android.history

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.libraryProofStats

/** Real app/TCP; failures and empty history are explicitly injected test-server responses. */
class NativeHistoryRecoveryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun manualRetryKeepsTheTargetAndRecoversFromExplicitFailureAndEmptyResponses() {
        val app = HistoryUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.confirmed(); val owner = app.sessionState().ownerId
            historyFault("reset"); historyFault("fail")
            compose.onNodeWithTag("history-open").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == HistoryPhase.ERROR }
            assertEquals(HistoryIssue.CONNECTION_OR_CONTRACT, app.state().issue)
            assertEquals(owner, app.sessionState().ownerId); assertNull(app.state().snapshot)
            compose.waitForIdle(); assertEquals(1, historyFault().getJSONArray("reads").length())
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick(); app.ready()
            assertEquals(2, historyFault().getJSONArray("reads").length())
            historyFault("empty")
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick(); app.ready()
            assertTrue(app.state().snapshot!!.runs.isEmpty()); assertTrue(app.state().snapshot!!.events.isEmpty())
            compose.onNodeWithText("Chưa có lần OCR trong lịch sử.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Chưa có thao tác trong lịch sử.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick(); app.ready()
            assertEquals(2, app.state().snapshot!!.runs.size); assertEquals(4, app.state().snapshot!!.events.size)
            assertEquals(4, historyFault().getJSONArray("reads").length())
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { historyFault("release"); historyFault("reset"); app.logout() }
    }
    @Test fun recreationReadsAgainOnlyWhenHistoryWasOpenAndNeverChangesTheReview() {
        val app = HistoryUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.confirmed(); app.open(); val target = app.state().target
            historyFault("reset")
            compose.activityRule.scenario.recreate(); app.ready()
            assertEquals(target, app.state().target); assertEquals(3L, app.reviewState().snapshot!!.revision)
            assertFalse(app.reviewState().dirty)
            assertEquals(1, historyFault().getJSONArray("reads").length())
            compose.onNodeWithTag("history-close").performScrollTo().performClick()
            historyFault("reset")
            compose.activityRule.scenario.recreate()
            compose.waitUntil(20_000) { app.sessionState().verified && app.state().target == target && app.state().phase == HistoryPhase.CLOSED }
            assertFalse(app.state().open); assertNull(app.state().snapshot)
            assertEquals(0, historyFault().getJSONArray("reads").length())
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { historyFault("release"); historyFault("reset"); app.logout() }
    }
}
