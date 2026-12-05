package vn.edu.docintel.android.session

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import org.docintel.client.SessionCodec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.SessionPanel

/** UI behavior with a controlled gateway. Native TCP proof is a separate test class. */
class SessionPanelTest {
    @get:Rule val compose = createComposeRule()
    private class Fake : SessionGateway {
        var owner: String? = null
        override suspend fun probe() = BackendStatus(false, false, "session")
        override suspend fun refresh() = SessionCodec.State("session", owner, owner?.let { "c".repeat(43) })
        override suspend fun login(username: String, password: CharArray): SessionCodec.State {
            assertEquals("alpha", username); assertEquals("synthetic-passphrase", String(password))
            password.fill('\u0000'); owner = "a".repeat(32); return refresh()
        }
        override fun prepareLogout(): LogoutDelivery {
            owner = null
            return object : LogoutDelivery {
                override suspend fun send() { }
                override fun close() { }
            }
        }
        override fun forget() { owner = null }
    }
    private fun launch() {
        val model = SessionViewModel({ Fake() }, true)
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) { SessionPanel(model) } } }
    }

    @Test fun connectionShowsNotReadyWithoutClaimingOcrSuccess() {
        launch()
        compose.onNodeWithText("Kiểm tra kết nối").performScrollTo().performClick()
        compose.onNodeWithText("Đã kết nối; backend chưa sẵn sàng xử lý").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("OCR chưa sẵn sàng; chưa thể gửi ảnh").assertExists()
        compose.onNodeWithText("Chưa đăng nhập").assertExists()
    }

    @Test fun loginErasesPasswordAndLogoutReturnsToAnonymous() {
        launch()
        compose.onNodeWithText("Kiểm tra kết nối").performScrollTo().performClick()
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.onNodeWithText("Phiên đăng nhập đã xác minh").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Mật khẩu").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
        compose.onNodeWithText("Chưa đăng nhập").performScrollTo().assertIsDisplayed()
    }

    @Test fun invalidConfigurationDoesNotOfferLogin() {
        launch()
        compose.onNodeWithText("Địa chỉ backend").performScrollTo().performTextReplacement("http://192.168.1.2:8000")
        compose.onNodeWithText("Kiểm tra kết nối").performScrollTo().performClick()
        compose.onNodeWithText("Địa chỉ không hợp lệ.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đăng nhập").assertDoesNotExist()
    }
}
