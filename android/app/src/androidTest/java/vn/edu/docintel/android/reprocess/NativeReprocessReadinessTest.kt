package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Controlled operational readiness/provider outcomes with real app/transport/CAS, no OCR. */
class NativeReprocessReadinessTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun freshAdmissionRejectsChangedReadinessAndRefreshedUiDisablesPreparation() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            val before = reprocessFixture(); reprocessFixture("not-ready")
            compose.onNodeWithTag("reprocess-prepare").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.ERROR }
            assertEquals(ReprocessIssue.NOT_READY, app.state().issue)
            assertEquals(before.getInt("posts"), reprocessFixture().getInt("posts"))
            app.main { app.session().refresh() }
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy &&
                app.sessionState().backend?.ready == false && !app.main { app.model().paused } }
            compose.onNodeWithTag("reprocess-prepare").performScrollTo().assertIsNotEnabled()
            reprocessFixture("ready"); app.main { app.session().refresh() }
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy &&
                app.sessionState().backend?.ready == true && app.reviewState().accessVerified && !app.reviewState().busy }
            app.prepare(); compose.onNodeWithTag("reprocess-dismiss").performClick()
            assertEquals(before.getInt("posts"), reprocessFixture().getInt("posts"))
            assertEquals(before.getInt("runs"), reprocessFixture().getInt("runs"))
        } finally { reprocessFixture("ready"); app.cleanup() }
    }
    @Test fun failedCompletionNeverExposesSuccessReviewOrExportForTheNewRun() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            reprocessFixture("failed"); app.prepare(); val before = reprocessFixture(); app.confirm()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.FAILED }
            assertEquals("failed", app.state().result!!.status); assertNotEquals(app.oldRun, app.state().result!!.runId)
            compose.onNodeWithText("Lần OCR mới thất bại. Chưa có kết quả mới để sửa.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("review-confirm").assertDoesNotExist()
            compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
            assertNull(app.reviewState().snapshot); assertFalse(app.reviewState().canExport)
            val after = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            assertEquals(before.getInt("revisions"), after.getInt("revisions"))
        } finally { app.cleanup() }
    }
}
