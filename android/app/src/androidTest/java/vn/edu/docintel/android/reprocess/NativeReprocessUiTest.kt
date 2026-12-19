package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.LibraryDocumentType
import vn.edu.docintel.android.documents.LibraryPhase
import vn.edu.docintel.android.history.HistoryAction
import vn.edu.docintel.android.history.HistoryPhase
import vn.edu.docintel.android.history.HistoryViewModel

/** Actual app with real product POST/CAS; operational admission and completion are controlled/no OCR. */
class NativeReprocessUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun filteredLibraryKeepsSelectionAndOpenHistoryFollowsTheNewReviewRun() {
        val app = ReprocessUiHarness(compose); app.login()
        fun history() = app.main { ViewModelProvider(compose.activity)[HistoryViewModel::class.java].state }
        try {
            compose.onNodeWithContentDescription("Loại tài liệu").performScrollTo()
            compose.onNodeWithTag("library-filter-type-hoa_don").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.libraryState().phase == LibraryPhase.READY &&
                app.libraryState().request.filters.type == LibraryDocumentType.INVOICE }
            assertEquals(app.documentId, app.libraryState().selected!!.documentId)
            compose.onNodeWithTag("history-open").performScrollTo().performClick()
            compose.waitUntil(20_000) { history().phase == HistoryPhase.READY }
            compose.onNodeWithTag("history-latest-${app.oldRun}").performScrollTo().assertIsDisplayed()
            val before = reprocessFixture()
            app.prepare(); app.confirm(); app.done()
            val newRun = app.state().result!!.runId
            compose.waitUntil(20_000) { history().phase == HistoryPhase.READY && history().target?.latestRunId == newRun }
            compose.onNodeWithTag("history-latest-$newRun").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("history-latest-${app.oldRun}").assertDoesNotExist()
            val snapshot = app.reviewState().snapshot!!
            assertTrue(snapshot.decisions.values.none { it.isReviewed })
            compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals(
                compose.activity.getString(R.string.review_progress_count, 0, snapshot.definitions.size))
            assertEquals(newRun, app.reviewState().snapshot!!.target.runId)
            assertEquals(LibraryDocumentType.INVOICE, app.libraryState().request.filters.type)
            val after = reprocessFixture()
            assertEquals(before.getInt("posts") + 1, after.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, after.getInt("runs"))
            val writesBeforeRefresh = after.getInt("document_writes")
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick()
            compose.waitUntil(20_000) { history().phase == HistoryPhase.READY &&
                history().snapshot?.events?.any { it.runId == newRun && it.action == HistoryAction.PROCESSED } == true }
            compose.onNodeWithText("Đã xử lý OCR xong").performScrollTo().assertIsDisplayed()
            val refreshed = reprocessFixture()
            for (key in listOf("posts", "runs", "revisions", "events")) assertEquals(after.getInt(key), refreshed.getInt(key))
            assertEquals(writesBeforeRefresh, refreshed.getInt("document_writes"))
        } finally { app.cleanup() }
    }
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
