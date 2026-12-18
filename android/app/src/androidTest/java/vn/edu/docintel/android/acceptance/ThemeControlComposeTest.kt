package vn.edu.docintel.android.acceptance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.*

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
}
