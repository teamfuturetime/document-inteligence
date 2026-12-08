package vn.edu.docintel.android.upload

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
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
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Real UI/session/content-provider/raw upload/worker/poll chain; picker dialog tested separately. */
class NativeUploadUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(120)).around(compose)
    private fun models(block: (SessionViewModel, SelectionViewModel, UploadViewModel) -> Unit) = compose.runOnUiThread {
        val store = ViewModelProvider(compose.activity)
        block(store[SessionViewModel::class.java], store[SelectionViewModel::class.java], store[UploadViewModel::class.java])
    }
    private fun phase(): UploadPhase {
        var value = UploadPhase.EMPTY; models { _, _, upload -> value = upload.state.phase }; return value
    }
    private fun count(): Int {
        var client: SessionClient? = null
        models { session, _, _ -> client = session.productClient() }
        val request = ApiTransport.Request("GET", "/api/v1/documents", checkNotNull(client).lease().headers(), byteArrayOf())
        val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
        val result = try { HttpUrlConnectionTransport(endpoint).execute(request, CallCancellation()) } finally { request.discard() }
        assertEquals(200, result.status); return JSONObject(String(result.body())).getInt("total")
    }

    @Test fun loginUriUploadRecreationResultAndLogoutKeepOneOwnedDocument() {
        models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
        compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
        compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
        compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.ownerId != null }; ready }
        compose.waitForIdle()
        val before = count()
        models { _, selection, _ -> selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        compose.waitUntil(15_000) { var ready = false; models { _, selection, _ -> ready = selection.state is SelectionState.Ready }; ready }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(90_000) { phase() in setOf(UploadPhase.SUCCEEDED, UploadPhase.ERROR, UploadPhase.FAILED) }
        assertEquals(UploadPhase.SUCCEEDED, phase())
        compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
        assertEquals(before + 1, count())
        compose.onNodeWithText("OCR đã hoàn tất").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
        compose.waitUntil(15_000) { phase() == UploadPhase.EMPTY }
        models { _, selection, _ -> assertEquals(SelectionState.Empty, selection.state) }
    }
}
