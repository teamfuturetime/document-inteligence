package vn.edu.docintel.android.upload

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.platform.app.InstrumentationRegistry
import vn.edu.docintel.android.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.GoogleConsentPanel
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.session.RecognitionProvider

class GoogleConsentPanelTest {
    @get:Rule val compose=createComposeRule()
    private fun context()=ConsentContext(1,1,"hoa_don","sample",RecognitionProvider.GOOGLE,"synthetic-model")
    private fun accept() {
        compose.onNodeWithText("Xác nhận ảnh cho Google").performClick()
        compose.onNodeWithText("Tôi có quyền sử dụng mẫu ảnh này").performClick()
        compose.onNodeWithText("Tôi đồng ý gửi ảnh hiện tại đến Google").performClick()
        compose.onNodeWithText("Đồng ý, chuẩn bị").performClick()
    }
    @Test fun requiresTwoIndependentChoicesAndNeverAutomaticallySends() {
        var calls=0
        compose.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(context(),true,"synthetic-model",{}, { calls++ }) } }
        compose.onNodeWithText("Xác nhận ảnh cho Google").performClick()
        compose.onNodeWithText("Đồng ý, chuẩn bị").assertIsNotEnabled()
        compose.onNodeWithText("Tôi có quyền sử dụng mẫu ảnh này").performClick()
        compose.onNodeWithText("Đồng ý, chuẩn bị").assertIsNotEnabled()
        compose.onNodeWithText("Không gửi, quay lại").performClick()
        compose.runOnIdle { assertEquals(0,calls) }
        accept(); compose.runOnIdle {assertEquals(1,calls)}
    }
    @Test fun changingContextRevokesPreviouslyPreparedApproval() {
        var ctx by mutableStateOf(context());var consent:UploadConsent?=null
        compose.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(ctx,true,ctx.model,{}, {consent=it}) } }
        for (changed in listOf(context().copy(owner=2),context().copy(selection=2),context().copy(kind="don_de_nghi"),context().copy(origin="synthetic"),context().copy(provider=RecognitionProvider.LOCAL),context().copy(model="other"))) {
            compose.runOnIdle {ctx=context()};compose.waitForIdle();accept()
            compose.runOnIdle {assertTrue(consent!!.approve());ctx=changed}
            compose.waitForIdle();compose.runOnIdle {assertFalse(consent!!.approve())}
        }
    }
    @Test fun recreationDoesNotRestoreConsentOrTriggerAction() {
        val restoration=StateRestorationTester(compose);var consent:UploadConsent?=null;var calls=0
        restoration.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(context(),true,"synthetic-model",{}, {consent=it;calls++}) } }
        accept();restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {assertFalse(consent!!.approve());assertEquals(1,calls)}
        compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.google_prepared)).assertDoesNotExist()
    }
    @Test fun recreationWhileDialogOpenDropsBothDecisions() {
        val restoration=StateRestorationTester(compose);var calls=0
        restoration.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(context(),true,"synthetic-model",{}, {calls++}) } }
        compose.onNodeWithText("Xác nhận ảnh cho Google").performClick()
        compose.onNodeWithText("Tôi có quyền sử dụng mẫu ảnh này").performClick()
        compose.onNodeWithText("Tôi đồng ý gửi ảnh hiện tại đến Google").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {assertEquals(0,calls)}
        compose.onNodeWithText("Đồng ý, chuẩn bị").assertDoesNotExist()
        compose.onNodeWithText("Xác nhận ảnh cho Google").performClick()
        compose.onNodeWithText("Đồng ý, chuẩn bị").assertIsNotEnabled()
    }
    @Test fun unavailableReadinessDoesNotOfferConfirmationButLocalRemainsSelectable() {
        var selected:RecognitionProvider?=null
        compose.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(context(),false,null,{selected=it},{fail("Must not prepare")}) } }
        compose.onNodeWithText("Xác nhận ảnh cho Google").assertIsNotEnabled()
        compose.onNodeWithText("Local (chưa xác định)").performClick()
        compose.runOnIdle {assertEquals(RecognitionProvider.LOCAL,selected)}
    }
    @Test fun applicationHasNoGoogleChoice() {
        compose.setContent { DocumentIntelligenceTheme { GoogleConsentPanel(context().copy(kind="don_de_nghi",provider=RecognitionProvider.LOCAL),false,null,{}, {fail("Must not prepare")}) } }
        compose.onNodeWithText("Google",substring=false).assertDoesNotExist()
        compose.onNodeWithText("Local (chưa xác định)").assertExists()
    }
}
