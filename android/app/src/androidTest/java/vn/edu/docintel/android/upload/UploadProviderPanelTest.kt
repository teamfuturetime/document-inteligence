package vn.edu.docintel.android.upload

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.R
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.UploadPanel

class UploadProviderPanelTest {
    @get:Rule val compose=createComposeRule()
    private fun text(id:Int)=InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    @Test fun googleOnlyDarkLargeFontPreparesWithoutStartingLocalTransport() {
        var prepared=0
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.3f)) {
                DocumentIntelligenceTheme(darkTheme=true) { Surface {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        UploadPanel(UploadUiState(),true,{_,_->fail("No Local POST")},{fail("No retry")},{},{},
                            isDocumentReady={false},googleModel="synthetic-model",googleReady={true},onGooglePrepared={prepared++})
                    }
                } }
            }
        }
        compose.onNodeWithText(text(R.string.provider_google)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.google_prepare)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.google_rights)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.google_send)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.google_warning)).assertIsDisplayed()
        val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        assertNotNull(bitmap)
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,"issue221-ui.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        compose.onNodeWithText(text(R.string.google_accept)).performClick()
        compose.runOnIdle {assertEquals(1,prepared)}
    }
    @Test fun localRemainsExplicitAndBusyProviderCannotClearOperation() {
        var sends=0;var changes=0
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            UploadPanel(UploadUiState(phase=UploadPhase.UPLOADING),true,{_,_->sends++},{},{},{changes++},googleReady={true})
        } } }
        compose.onNodeWithText(text(R.string.provider_google)).performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {assertEquals(0,sends);assertEquals(0,changes)}
    }
}
