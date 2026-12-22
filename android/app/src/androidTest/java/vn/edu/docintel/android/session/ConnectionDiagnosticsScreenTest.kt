package vn.edu.docintel.android.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import org.docintel.client.SessionCodec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.ConnectionDiagnosticsScreen
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.SessionPanel

/** Controlled UI/gateway only. Actual TCP and SQLite counters are covered separately. */
class ConnectionDiagnosticsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val paddle = BackendStatus(true, false, "session", providerMode = "paddleocr", appVersion = "0.12.0",
        supportedSchemas = setOf("hoa_don@1.0.0", "hoa_don@2.0.0"), maxUploadBytes = 3145728)
    @Test fun knownMetadataAndLastRowRemainReadableAtLargeFont() {
        var closed = false
        compose.setContent { DocumentIntelligenceTheme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                ConnectionDiagnosticsScreen(ConnectionDiagnostics.from(paddle), "1.2.3 (7)", true, false, {}, { closed = true })
            }
        } }
        compose.onNodeWithTag("diagnostics-app-version").assertTextEquals("1.2.3 (7)")
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("0.12.0")
        compose.onNodeWithTag("diagnostics-profile").performScrollTo().assertTextEquals("PaddleOCR").assertIsDisplayed()
        compose.onNodeWithTag("diagnostics-ready").performScrollTo().assertTextEquals("Sẵn sàng")
        compose.onNodeWithTag("diagnostics-ocr-ready").performScrollTo().assertTextEquals("Chưa sẵn sàng")
        compose.onNodeWithTag("diagnostics-schemas").performScrollTo().assertTextContains("hoa_don@2.0.0", substring = true)
        compose.onNodeWithTag("diagnostics-max-bytes").performScrollTo().assertTextEquals("3145728 byte").assertIsDisplayed()
        compose.onNodeWithTag("diagnostics-close").performClick(); assertTrue(closed)
    }
    @Test fun unavailableMetadataIsExplicitAndDoesNotInventDefaults() {
        compose.setContent { DocumentIntelligenceTheme {
            ConnectionDiagnosticsScreen(null, "1.2.3 (7)", false, false, { fail("Unconfigured refresh") }, {})
        } }
        for (tag in listOf("backend-version", "profile", "ready", "ocr-ready", "schemas", "media", "max-bytes")) {
            compose.onNodeWithTag("diagnostics-$tag").performScrollTo().assertTextEquals("Không rõ / chưa có dữ liệu")
        }
        compose.onNodeWithTag("diagnostics-refresh").assertIsNotEnabled()
        compose.onNodeWithText("5242880 byte").assertDoesNotExist()
    }
    @Test fun partialUnknownAndPrivateStringsAreNeverEchoed() {
        val snapshot = ConnectionDiagnostics.from(paddle.copy(appVersion = "token-private-canary", providerMode = "private-canary",
            supportedSchemas = setOf("hoa_don@2.0.0", "owner-private-canary"), uploadMediaTypes = setOf("content://private-canary"),
            geminiModel = "password-private-canary", geminiError = "cookie-private-canary", features = mapOf("csrf-private-canary" to "private-canary")))
        compose.setContent { DocumentIntelligenceTheme { ConnectionDiagnosticsScreen(snapshot, "1.0.0 (1)", true, false, {}, {}) } }
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("Không rõ / chưa có dữ liệu")
        compose.onNodeWithTag("diagnostics-profile").performScrollTo().assertTextEquals("Không rõ / chưa có dữ liệu")
        compose.onNodeWithTag("diagnostics-schemas").performScrollTo().assertTextContains("hoa_don@2.0.0", substring = true)
        compose.onNodeWithTag("diagnostics-media").performScrollTo().assertTextEquals("Không rõ / chưa có dữ liệu")
        compose.onNodeWithText("private-canary", substring = true).assertDoesNotExist()
    }
    @Test fun checkingWithdrawsOldValuesAndOpeningNeverRefreshesAutomatically() {
        var snapshot by mutableStateOf<ConnectionDiagnostics?>(ConnectionDiagnostics.from(paddle))
        var checking by mutableStateOf(false); var refreshes = 0
        compose.setContent { DocumentIntelligenceTheme {
            ConnectionDiagnosticsScreen(snapshot, "1.0.0 (1)", true, checking, { refreshes++ }, {})
        } }
        compose.runOnIdle { assertEquals(0, refreshes); snapshot = null; checking = true }
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("Không rõ / chưa có dữ liệu")
        compose.onNodeWithText("PaddleOCR").assertDoesNotExist()
        compose.onNodeWithTag("diagnostics-refresh").assertIsNotEnabled()
        compose.runOnIdle { snapshot = ConnectionDiagnostics.from(paddle.copy(providerMode = "tesseract", appVersion = "2.0.0")); checking = false }
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("2.0.0")
        compose.onNodeWithTag("diagnostics-profile").performScrollTo().assertTextEquals("Tesseract")
        compose.onNodeWithTag("diagnostics-refresh").performClick(); assertEquals(1, refreshes)
    }
    @Test fun sessionPanelEntryRefreshAndLogoutUseCurrentGenerationOnly() {
        val gateway = object : SessionGateway {
            var probes = 0; var sessionReads = 0
            override suspend fun probe() = paddle.also { probes++ }
            override suspend fun refresh() = SessionCodec.State("session", "a".repeat(32), "c".repeat(43)).also { sessionReads++ }
            override suspend fun login(username: String, password: CharArray): SessionCodec.State = error("No login needed")
            override fun prepareLogout() = object : LogoutDelivery { override suspend fun send() {}; override fun close() {} }
            override fun forget() { }
        }
        val model = SessionViewModel({ gateway }, true)
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) { SessionPanel(model) } } }
        compose.runOnIdle { model.configure(ConnectionSettings.defaults(true)) }
        compose.waitUntil(5000) { model.state.verified && !model.state.busy }
        val before = gateway.probes
        compose.onNodeWithTag("diagnostics-open").performScrollTo().performClick()
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("0.12.0")
        compose.runOnIdle { assertEquals(before, gateway.probes) }
        compose.onNodeWithTag("diagnostics-refresh").performClick()
        compose.waitUntil(5000) { model.state.verified && !model.state.busy && gateway.probes == before + 1 }
        assertEquals(gateway.probes, gateway.sessionReads)
        compose.runOnIdle { model.logout() }
        compose.waitUntil(5000) { !model.state.busy }
        compose.onNodeWithTag("diagnostics-backend-version").assertTextEquals("Không rõ / chưa có dữ liệu")
        compose.onNodeWithTag("diagnostics-close").performClick()
        compose.onNodeWithTag("connection-diagnostics").assertDoesNotExist()
        compose.runOnIdle { model.disconnect() }
    }
    @Test fun emptyPublishedListsAreDifferentFromUnavailableMetadata() {
        compose.setContent { DocumentIntelligenceTheme {
            ConnectionDiagnosticsScreen(ConnectionDiagnostics.from(paddle.copy(supportedSchemas = emptySet(), uploadMediaTypes = emptySet())), "1.0.0 (1)", true, false, {}, {})
        } }
        compose.onNodeWithTag("diagnostics-schemas").performScrollTo().assertTextEquals("Backend không công bố mục nào")
        compose.onNodeWithTag("diagnostics-media").performScrollTo().assertTextEquals("Backend không công bố mục nào")
    }
}
