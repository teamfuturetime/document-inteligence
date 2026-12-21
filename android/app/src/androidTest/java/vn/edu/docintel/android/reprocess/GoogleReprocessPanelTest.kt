package vn.edu.docintel.android.reprocess

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.history.*
import vn.edu.docintel.android.ui.*
import vn.edu.docintel.android.upload.ProductJson

/** Controlled metadata/panel callbacks, with real Activity rotation/recreation. No Google call. */
class GoogleReprocessPanelTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun rotationAndRecreationClearCheckedConsentWithoutSendingAndCancelDoesNotPost() {
        val bytes=InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use {it.readBytes()}
        val ticket=ReprocessTicket.fromLatest(ProductJson.decode(bytes));var posts=0;var dismisses=0
        val scenario=compose.activityRule.scenario
        fun show()=scenario.onActivity {activity->activity.setContent {DocumentIntelligenceTheme {
            ReprocessPanel(ReprocessUiState(ticket.target,ReprocessPhase.CONFIRMING,ticket=ticket),true,true,null,
                {},{fail("Local confirmation used for Google")},{dismisses++},{},{},{},onGoogleConfirm={posts++})
        }}}
        show()
        val confirm=compose.onNodeWithTag("reprocess-confirm")
        confirm.assertIsNotEnabled();compose.onNodeWithTag("reprocess-google-consent").performScrollTo().performClick()
        confirm.assertIsEnabled();compose.runOnIdle{assertEquals(0,posts)}
        scenario.onActivity{it.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE}
        compose.waitUntil(8000){compose.activity.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE}
        scenario.recreate();show()
        compose.onNodeWithTag("reprocess-google-consent").performScrollTo().assertIsOff()
        confirm.assertIsNotEnabled();compose.runOnIdle{assertEquals(0,posts)}
        compose.onNodeWithTag("reprocess-dismiss").performClick();compose.runOnIdle{assertEquals(0,posts);assertEquals(1,dismisses)}
    }
    @Test fun historyShowsActualPrimaryErrorAndNeverClaimsFailedFallbackSucceeded() {
        val target=HistoryTarget("a".repeat(32),"b".repeat(32),"c".repeat(64))
        val wire=mapOf("runs" to listOf(mapOf("run_id" to target.latestRunId,"status" to "failed","created_at" to "2026-12-20T00:00:00Z","finished_at" to null,
            "error_code" to "GEMINI_TIMEOUT","metadata" to mapOf("provider" to "gemini","model" to "controlled-fallback","primary_model" to "controlled-primary","primary_error" to "GEMINI_QUOTA"))),"events" to emptyList<Any>())
        val snapshot=HistorySnapshot.fromWire(wire,target)
        compose.setContent {DocumentIntelligenceTheme {Column(Modifier.verticalScroll(rememberScrollState())) {
            HistoryPanel(HistoryUiState(target,true,HistoryPhase.READY,snapshot),{},{},{})
        }}}
        compose.onNodeWithText("Model được ghi nhận cho lượt thử: controlled-fallback").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Model chính: controlled-primary").assertExists()
        compose.onNodeWithText("Lỗi model chính: GEMINI_QUOTA").assertExists()
        compose.onNodeWithText("Google xử lý quá thời gian.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Lượt xử lý bằng model dự phòng đã thành công.").assertDoesNotExist()
    }
}
