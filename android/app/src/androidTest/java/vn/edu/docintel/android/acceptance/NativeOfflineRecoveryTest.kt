package vn.edu.docintel.android.acceptance

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionIssue
import vn.edu.docintel.android.session.SessionUiState
import vn.edu.docintel.android.session.SessionViewModel

/** Real per-package network denial on the dedicated API36 AVD, with exact firewall restoration. */
class NativeOfflineRecoveryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
        val text = it.bufferedReader().readText().trim()
        if (text.contains("Error", ignoreCase = true) || text.contains("Exception")) throw IOException("AVD network-control command failed")
        text
    }
    private fun model(block: (SessionViewModel) -> Unit) = compose.runOnUiThread {
        block(ViewModelProvider(compose.activity)[SessionViewModel::class.java])
    }
    private fun state(): SessionUiState { var value = SessionUiState(); model { value = it.state }; return value }
    private fun count(): Int {
        var client: SessionClient? = null; model { client = it.productClient() }
        val request = ApiTransport.Request("GET", "/api/v1/documents", checkNotNull(client).lease().headers(), byteArrayOf())
        val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
        val response = try { HttpUrlConnectionTransport(endpoint).execute(request, CallCancellation()) } finally { request.discard() }
        assertEquals(200, response.status); return JSONObject(String(response.body())).getInt("total")
    }

    @Test fun offlineRefreshHidesOwnerAndReadOnlyRecoveryDoesNotReplayWrites() {
        check(Build.HARDWARE.contains("ranchu") && Build.VERSION.SDK_INT >= 36) { "Requires dedicated API36 AVD" }
        val packageName = compose.activity.packageName
        val originalChain = shell("cmd connectivity get-chain3-enabled")
        val originalPackage = shell("cmd connectivity get-package-networking-enabled $packageName")
        val chain = when (originalChain) {
            "chain:enabled" -> "true"
            "chain:disabled" -> "false"
            else -> error("Unexpected AVD firewall chain state")
        }
        val allowed = when (originalPackage) {
            "$packageName:allow" -> "true"
            "$packageName:deny" -> "false"
            else -> error("Unexpected AVD package firewall state")
        }
        model { it.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { state().verified }
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.waitUntil(15_000) { state().ownerId != null }
        val owner = state().ownerId
        val before = count()
        try {
            shell("cmd connectivity set-chain3-enabled true")
            shell("cmd connectivity set-package-networking-enabled false $packageName")
            assertEquals("chain:enabled", shell("cmd connectivity get-chain3-enabled"))
            assertEquals("$packageName:deny", shell("cmd connectivity get-package-networking-enabled $packageName"))
            model { it.refresh() }
            compose.waitUntil(20_000) { !state().busy && state().issue != null }
            assertEquals(SessionIssue.CONNECTION, state().issue)
            assertFalse(state().verified); assertNull(state().ownerId)
        } finally {
            shell("cmd connectivity set-package-networking-enabled $allowed $packageName")
            shell("cmd connectivity set-chain3-enabled $chain")
        }
        assertEquals(originalChain, shell("cmd connectivity get-chain3-enabled"))
        assertEquals(originalPackage, shell("cmd connectivity get-package-networking-enabled $packageName"))
        model { it.refresh() }
        compose.waitUntil(15_000) { state().verified }
        assertEquals(owner, state().ownerId)
        assertEquals(before, count())
        compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
    }
}
