package vn.edu.docintel.android.review

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.R
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.ExportFailureNotice

class ExportFailureNoticeTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    @Test fun downloadContractPermissionAndIoMessagesAreDistinctAndNeverExposeRawFailures() {
        var failure by mutableStateOf(ExportFailure.at(ExportPhase.DOWNLOAD, java.io.IOException("private-canary")))
        compose.setContent { DocumentIntelligenceTheme { ExportFailureNotice(failure) } }
        val cases = listOf(
            failure to R.string.export_download_failed,
            ExportFailure.at(ExportPhase.DOWNLOAD, ReviewContractException()) to R.string.export_contract_failed,
            ExportFailure.at(ExportPhase.DESTINATION, SecurityException("content://private-canary")) to R.string.export_destination_permission,
            ExportFailure.at(ExportPhase.DESTINATION, java.io.IOException("private-canary")) to R.string.export_destination_io,
            ExportFailure(ExportPhase.DESTINATION, ExportFailureReason.DEADLINE, true) to R.string.export_destination_deadline,
        )
        for ((next, id) in cases) {
            compose.runOnIdle { failure = next }
            compose.onNodeWithText(text(id)).assertIsDisplayed()
            compose.onNodeWithTag("review-export-file-warning").assertIsDisplayed()
            compose.onNodeWithText("private-canary", substring = true).assertDoesNotExist()
        }
    }
    @Test fun everyPostWriteFailureWarnsThatTheDestinationMayAlreadyExist() {
        var failure by mutableStateOf(ExportFailure(ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.SNAPSHOT, true))
        compose.setContent { DocumentIntelligenceTheme { ExportFailureNotice(failure) } }
        for ((reason, id) in listOf(ExportFailureReason.SNAPSHOT to R.string.export_after_write_changed,
            ExportFailureReason.SESSION to R.string.export_after_write_session,
            ExportFailureReason.CONTRACT to R.string.export_after_write_contract,
            ExportFailureReason.DEADLINE to R.string.export_after_write_deadline,
            ExportFailureReason.TRANSPORT to R.string.export_after_write_unverified)) {
            compose.runOnIdle { failure = failure.copy(reason = reason) }
            compose.onNodeWithText(text(id)).assertIsDisplayed()
            compose.onNodeWithText(text(R.string.export_file_may_exist)).assertIsDisplayed()
        }
    }
    @Test fun chooserFailureDoesNotClaimAFileExistsOrThatAWriteFailed() {
        compose.setContent { DocumentIntelligenceTheme {
            ExportFailureNotice(ExportFailure(ExportPhase.CHOOSER, ExportFailureReason.LAUNCH, false))
        } }
        compose.onNodeWithText(text(R.string.export_chooser_failed)).assertIsDisplayed()
        compose.onNodeWithTag("review-export-file-warning").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.export_destination_io)).assertDoesNotExist()
    }
}
