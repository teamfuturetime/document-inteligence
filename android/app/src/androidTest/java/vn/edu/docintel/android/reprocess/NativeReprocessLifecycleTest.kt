package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.LibraryPhase

/** Actual app lifecycle; ACK hold and completion are explicit bounded fixture controls. */
class NativeReprocessLifecycleTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun recreationDuringHeldAckRequiresManualGetRecoveryAndNeverResubmits() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            app.prepare(); reprocessFixture("hold"); val before = reprocessFixture(); app.confirm()
            compose.waitUntil(5000) { reprocessFixture().getBoolean("held") }
            compose.activityRule.scenario.recreate()
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy &&
                app.state().phase == ReprocessPhase.RECOVERY_REQUIRED && !app.main { app.model().paused } }
            reprocessFixture("release"); compose.waitUntil(5000) { !reprocessFixture().getBoolean("held") }
            assertEquals(before.getInt("posts") + 1, reprocessFixture().getInt("posts"))
            compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
            compose.onNodeWithTag("reprocess-recover").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.COMPARISON }
            compose.onNodeWithTag("reprocess-adopt").performScrollTo().assertIsEnabled().performClick()
            app.done()
            assertEquals(before.getInt("posts") + 1, reprocessFixture().getInt("posts"))
            assertEquals(before.getInt("runs") + 1, reprocessFixture().getInt("runs"))
        } finally { app.cleanup() }
    }
    @Test fun switchingOwnerWhileAckIsHeldClearsTheOperationAndNeverReplaysItForTheNewOwner() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            app.prepare(); reprocessFixture("hold"); val before = reprocessFixture(); val alpha = app.sessionState().ownerId
            app.confirm(); compose.waitUntil(5000) { reprocessFixture().getBoolean("held") }
            app.main { app.session().login("beta", "synthetic-passphrase-96".toCharArray()) }
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy && app.sessionState().ownerId != null &&
                app.sessionState().ownerId != alpha && app.libraryState().phase == LibraryPhase.READY }
            reprocessFixture("release"); compose.waitUntil(5000) { !reprocessFixture().getBoolean("held") }; compose.waitForIdle()
            assertNull(app.state().source); assertNull(app.state().result); assertNull(app.reviewState().snapshot)
            compose.onNodeWithTag("reprocess-panel").assertDoesNotExist()
            assertEquals(1, app.libraryState().page!!.total)
            assertEquals(before.getInt("posts") + 1, reprocessFixture().getInt("posts"))
            assertEquals(before.getInt("runs") + 1, reprocessFixture().getInt("runs"))
        } finally { app.cleanup() }
    }
    @Test fun stoppingPendingPollingKeepsGetOnlyRecoveryUntilTheUserAdoptsTheCurrentRun() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            reprocessFixture("pause-completion"); app.prepare(); val before = reprocessFixture(); app.confirm()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.POLLING }
            compose.onNodeWithTag("reprocess-cancel").performScrollTo().performClick()
            assertEquals(ReprocessPhase.RECOVERY_REQUIRED, app.state().phase)
            compose.onNodeWithTag("reprocess-prepare").assertDoesNotExist()
            assertEquals(before.getInt("posts") + 1, reprocessFixture().getInt("posts"))
            reprocessFixture("resume-completion")
            compose.onNodeWithTag("reprocess-recover").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.COMPARISON }
            compose.onNodeWithTag("reprocess-adopt").performScrollTo().performClick(); app.done()
            assertEquals(before.getInt("posts") + 1, reprocessFixture().getInt("posts"))
        } finally { app.cleanup() }
    }
}
