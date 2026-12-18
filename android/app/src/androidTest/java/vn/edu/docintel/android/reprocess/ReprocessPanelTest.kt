package vn.edu.docintel.android.reprocess

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.ReprocessPanel
import vn.edu.docintel.android.upload.ProductDocument

internal fun controlledReprocessDocument() = ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64),
    "succeeded", emptyList(), null, mapOf("is_latest_run" to true, "latest_run_id" to "b".repeat(32)))
class ReprocessPanelTest {
    @get:Rule val compose = createComposeRule()
    @Test fun dialogShowsCapturedExpectedRunAndCanBeDismissedWithoutConfirmation() {
        val ticket = ReprocessTicket.fromLatest(controlledReprocessDocument()); var confirms = 0; var dismisses = 0
        compose.setContent { DocumentIntelligenceTheme {
            ReprocessPanel(ReprocessUiState(ticket.target, ReprocessPhase.CONFIRMING, ticket = ticket), true, true, null,
                {}, { confirms++ }, { dismisses++ }, {}, {}, {})
        } }
        compose.onNodeWithText("Lần hiện tại đã đọc: ${ticket.target.runId}").assertExists()
        compose.onNodeWithTag("reprocess-dismiss").performClick()
        compose.runOnIdle { assertEquals(0, confirms); assertEquals(1, dismisses) }
    }
    @Test fun uncertainAckOffersOnlyGetRecoveryAndNoPrepareOrConfirmAction() {
        var gets = 0
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            ReprocessPanel(ReprocessUiState(ReprocessTarget.fromDocument(controlledReprocessDocument()), ReprocessPhase.RECOVERY_REQUIRED,
                issue = ReprocessIssue.UNKNOWN_ACK), true, true, null,
                { fail("Prepare during unknown ACK") }, { fail("POST replay") }, {}, { gets++ }, {}, {})
        } } }
        compose.onNodeWithTag("reprocess-prepare").assertDoesNotExist()
        compose.onNodeWithTag("reprocess-confirm").assertDoesNotExist()
        compose.onNodeWithTag("reprocess-recover").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, gets) }
    }
    @Test fun dirtyReviewAndUnavailableAdmissionDisablePreparation() {
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            ReprocessPanel(ReprocessUiState(ReprocessTarget.fromDocument(controlledReprocessDocument())), false, true,
                LibraryNavigationBlock.UNSAVED_REVIEW, { fail("Blocked prepare") }, {}, {}, {}, {}, {})
        } } }
        compose.onNodeWithTag("reprocess-prepare").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Có chỉnh sửa chưa lưu.", substring = true).assertExists()
    }
}
