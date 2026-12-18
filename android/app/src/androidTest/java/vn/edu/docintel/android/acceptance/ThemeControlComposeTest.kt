package vn.edu.docintel.android.acceptance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import java.io.File
import android.app.Activity
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.*
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.UploadUiState

class ThemeControlComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actualMaterialSchemeChangesAndSelectedRadioHasAccessibleText() {
        val mode = mutableStateOf(ThemePreference.SYSTEM); val osDark = mutableStateOf(false)
        var observed = Color.Unspecified
        compose.setContent {
            DocumentIntelligenceTheme(darkTheme = mode.value.isDark(osDark.value)) {
                val background = MaterialTheme.colorScheme.background
                SideEffect { observed = background }
                Surface { ThemePreferenceControl(ThemePreferenceState(mode.value, loaded = true)) { mode.value = it } }
            }
        }
        compose.waitForIdle(); val light = observed
        fun choose(text: String) { compose.onNodeWithTag("theme-selector").performClick(); compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
        choose("Tối"); assertNotEquals(light, observed); val dark = observed
        compose.runOnIdle { osDark.value = true }; compose.waitForIdle(); assertEquals(dark, observed)
        choose("Sáng"); assertEquals(light, observed)
        choose("Theo hệ thống"); assertEquals(dark, observed)
        compose.runOnIdle { osDark.value = false }; compose.waitForIdle(); assertEquals(light, observed)
        compose.onNodeWithTag("theme-selector").performClick()
        compose.onNodeWithText("Theo hệ thống").assertIsSelected()
    }

    @Test fun failureAndBusyPresentationDoNotAdvertiseSuccessfulPersistence() {
        val state = mutableStateOf(ThemePreferenceState(loaded = true, issue = ThemePreferenceIssue.WRITE))
        compose.setContent { DocumentIntelligenceTheme { Surface { ThemePreferenceControl(state.value) {} } } }
        compose.onNodeWithTag("theme-storage-error").assertTextContains("Chưa lưu được", substring = true)
        compose.onNodeWithText("Giao diện: Theo hệ thống").assertExists()
        compose.runOnIdle { state.value = state.value.copy(saving = true) }
        compose.onNodeWithTag("theme-selector").assertIsNotEnabled()
    }

    @Test fun pendingUploadErrorAndDisabledPresentationUseBothPalettes() {
        val dark = mutableStateOf(false)
        var activity: Activity? = null
        compose.setContent {
            val host = LocalActivity.current
            SideEffect { activity = host }
            DocumentIntelligenceTheme(darkTheme = dark.value) {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ThemePreferenceControl(ThemePreferenceState(loaded = true, saving = true, issue = ThemePreferenceIssue.WRITE)) {}
                        UploadPanel(UploadUiState(phase = UploadPhase.POLLING), enabled = false,
                            onStart = { _, _ -> error("No upload from presentation fixture") },
                            onRetry = { error("No retry from presentation fixture") }, onCancel = {}, onChoiceChanged = {})
                        Text("Controlled presentation only — no backend/OCR")
                    }
                }
            }
        }
        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark.value = isDark }; compose.waitForIdle()
            compose.onNodeWithTag("theme-selector").assertIsNotEnabled()
            compose.onNodeWithTag("theme-storage-error").assertExists()
            compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithText("Backend đã nhận ảnh; đang chờ kết quả OCR…").performScrollTo().assertIsDisplayed()
            val host = checkNotNull(activity)
            UiAcceptanceArtifacts.capture(host, "theme187-controlled-pending-${if (isDark) "dark" else "light"}")
            compose.onNodeWithTag("theme-storage-error").performScrollTo().assertIsDisplayed()
            UiAcceptanceArtifacts.capture(host, "theme187-controlled-error-${if (isDark) "dark" else "light"}")
        }
    }
}
