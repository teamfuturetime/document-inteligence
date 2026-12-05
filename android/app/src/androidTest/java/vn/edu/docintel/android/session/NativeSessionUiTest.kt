package vn.edu.docintel.android.session

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Actual Compose → ViewModel → Android TCP → backend auth/SQLite, without OCR. */
class NativeSessionUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(60)).around(compose)
    private fun state(): SessionUiState {
        var result = SessionUiState()
        compose.runOnUiThread { result = ViewModelProvider(compose.activity)[SessionViewModel::class.java].state }
        return result
    }
    private fun ready() = compose.waitUntil(15000) { !state().busy && state().verified }

    @Test fun loginSurvivesActivityRecreationAndLogoutReachesBackend() {
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[SessionViewModel::class.java].configure(
                ConnectionSettings("http://10.0.2.2:18096", "http://localhost:5173"),
            )
        }
        ready()
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.waitUntil(15000) { state().ownerId != null }
        val owner = state().ownerId
        compose.activityRule.scenario.recreate()
        ready()
        assertEquals(owner, state().ownerId)
        compose.onNodeWithText("Mật khẩu").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithText("Phiên đăng nhập đã xác minh").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
        ready(); assertNull(state().ownerId)
        compose.onNodeWithText("Chưa đăng nhập").performScrollTo().assertIsDisplayed()
    }
}
