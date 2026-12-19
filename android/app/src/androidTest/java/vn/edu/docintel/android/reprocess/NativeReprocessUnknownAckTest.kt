package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Controlled malformed202 after real persistence; no claim of a physical TCP outage. */
class NativeReprocessUnknownAckTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun truncatedAckAllowsOnlyReadComparisonAndAdoptionWithoutASecondPost() {
        val app = ReprocessUiHarness(compose)
        app.login()
        try {
            app.prepare(); reprocessFixture("truncate")
            val before = reprocessFixture(); app.confirm()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.RECOVERY_REQUIRED }
            assertEquals(ReprocessIssue.UNKNOWN_ACK, app.state().issue); assertNull(app.state().result)
            compose.onNodeWithTag("reprocess-prepare").assertDoesNotExist()
            compose.onNodeWithTag("reprocess-confirm").assertDoesNotExist()
            compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
            compose.waitForIdle()
            val uncertain = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, uncertain.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, uncertain.getInt("runs"))
            assertEquals(before.getInt("gets"), uncertain.getInt("gets"))
            compose.onNodeWithTag("reprocess-recover").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.COMPARISON }
            assertNotEquals(app.oldRun, app.state().comparison!!.runId); assertNull(app.state().result)
            assertEquals(uncertain.getInt("posts"), reprocessFixture().getInt("posts"))
            compose.onNodeWithTag("reprocess-adopt").performScrollTo().assertIsEnabled().performClick()
            app.done()
            val after = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            assertEquals(1L, app.reviewState().snapshot!!.revision)
            assertFalse(app.reviewState().snapshot!!.confirmed)
        } finally { app.cleanup() }
    }
}
