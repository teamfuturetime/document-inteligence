package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Actual app dirty guard; pending export window is a controlled ticket, not a system SAF proof. */
class NativeReprocessGuardsTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun unsavedReviewDisablesReprocessAndDoesNotSendOrSaveAnything() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            val before = reprocessFixture()
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("25")
            compose.waitUntil(5000) { app.reviewState().dirty }
            compose.onNodeWithTag("reprocess-prepare").performScrollTo().assertIsNotEnabled().performClick()
            compose.waitForIdle()
            assertEquals(ReprocessPhase.IDLE, app.state().phase); assertTrue(app.reviewState().dirty)
            val after = reprocessFixture()
            assertEquals(before.getInt("posts"), after.getInt("posts"))
            assertEquals(before.getInt("runs"), after.getInt("runs"))
            assertEquals(before.getInt("revisions"), after.getInt("revisions"))
        } finally { app.cleanup() }
    }
    @Test fun pendingExportTicketLocksPreparationUntilItsControlledWindowIsCanceled() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            val before = reprocessFixture()
            assertTrue(app.reviewState().canExport)
            assertNotNull(app.main { app.review().prepareExport() })
            assertTrue(app.main { app.review().hasPendingExport })
            compose.onNodeWithTag("reprocess-prepare").performScrollTo().assertIsNotEnabled().performClick()
            compose.waitForIdle()
            assertEquals(ReprocessPhase.IDLE, app.state().phase)
            assertEquals(before.getInt("posts"), reprocessFixture().getInt("posts"))
            app.main { app.review().acceptExportResult(null) { app.session().refresh() } }
            compose.waitUntil(5000) { !app.main { app.review().hasPendingExport } }
            // Canceling the export revalidates the session; privacy gates hide the panel meanwhile.
            compose.waitUntil(5000) {
                app.sessionState().verified && !app.sessionState().busy &&
                    compose.onAllNodesWithTag("reprocess-prepare").fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithTag("reprocess-prepare").assertIsEnabled()
            assertEquals(before.getInt("posts"), reprocessFixture().getInt("posts"))
        } finally {
            app.main { app.review().acceptExportResult(null) { app.session().refresh() } }
            app.cleanup()
        }
    }
}
