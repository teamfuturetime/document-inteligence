package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Actual app with real product POST/CAS; operational admission and completion are controlled/no OCR. */
class NativeReprocessUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun dismissDoesNotWriteAndOneConfirmedClickMovesReviewToTheNewDraftRun() {
        val app = ReprocessUiHarness(compose)
        app.login()
        try {
            val before = reprocessFixture()
            app.prepare()
            compose.onNodeWithText("Lần hiện tại đã đọc: ${app.oldRun}").assertExists()
            compose.onNodeWithTag("reprocess-dismiss").performClick()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.IDLE && app.reviewState().accessVerified && !app.reviewState().busy }
            assertEquals(before.getInt("posts"), reprocessFixture().getInt("posts"))
            app.prepare(); app.confirm()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.POLLING }
            compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
            app.done()
            val snapshot = app.reviewState().snapshot!!
            assertNotEquals(app.oldRun, snapshot.target.runId); assertEquals(app.documentId, snapshot.target.documentId)
            assertEquals(1L, snapshot.revision); assertFalse(snapshot.confirmed); assertFalse(app.reviewState().canExport)
            assertFalse(app.reviewState().dirty); assertFalse(app.main { app.review().hasPendingExport })
            val after = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            assertEquals(before.getInt("documents"), after.getInt("documents"))
            assertEquals(before.getInt("events") + 2, after.getInt("events"))
        } finally { app.cleanup() }
    }
}
