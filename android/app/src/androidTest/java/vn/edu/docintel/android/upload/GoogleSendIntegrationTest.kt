package vn.edu.docintel.android.upload

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import org.docintel.client.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.R
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.UploadPanel

/** Actual Compose consent -> view model -> ProductHttp, using a controlled connection only. */
class GoogleSendIntegrationTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun twoDecisionsPrepareOnlyAndExplicitSendMakesExactlyOneGooglePost() {
        val endpoint = BackendEndpoint("http://10.0.2.2:18558", "http://localhost:5173", true)
        val client = SessionClient(endpoint, { _, _ -> ApiTransport.Response(200,
            mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")),
            """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}""".toByteArray()) }, SessionJson())
        client.login("alpha", "synthetic-passphrase".toCharArray(), CallCancellation())
        val image = SelectedImage(Uri.parse("content://controlled/ui-send"), "image/png", null, 3, "c".repeat(64))
        val payload = """{"document_id":"${"d".repeat(32)}","latest_run_id":"${"e".repeat(32)}","document_type":"hoa_don","data_origin":"synthetic","input_sha256":"${"c".repeat(64)}","status":"succeeded","is_latest_run":true,"definitions":[],"run":{"run_id":"${"e".repeat(32)}","status":"succeeded","fields":[],"spans":[],"warnings":[],"invoice":{"header":{},"rows":[]},"metadata":{"provider":"gemini","model":"controlled-result"}},"review":null}""".toByteArray()
        val sent = ByteArrayOutputStream(); var posts = 0; var captured: UploadOperation? = null
        val http = ProductHttp(endpoint, client, { uri ->
            posts++
            assertTrue(uri.rawQuery.endsWith("provider=gemini&send_to_google=true"))
            object : HttpURLConnection(URL("http://10.0.2.2:18558")) {
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() = Unit
                override fun getResponseCode() = 202
                override fun getInputStream() = ByteArrayInputStream(payload)
                override fun getOutputStream() = sent
            }
        })
        val model = UploadViewModel()
        val releaseUpload = CompletableDeferred<Unit>()
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation): ProductDocument {
                captured = operation
                releaseUpload.await() // Hold the POST until the shell's busy lock has recomposed.
                return http.upload(operation, byteArrayOf(1, 2, 3), CallCancellation())
            }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument = error("No GET for terminal result")
        }
        try {
            compose.setContent { DocumentIntelligenceTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    UploadPanel(model.state, true, { _, _ -> error("No Local send") }, model::retry, model::cancel, model::clear,
                        contextEnabled = !model.state.busy,
                        googleModel = "controlled-model", googleReady = { true },
                        onGooglePrepared = { model.prepareGoogle(GoogleUploadIntent(client.lease(), image, it)) },
                        onGoogleClear = model::clearGoogleConsent,
                        onGoogleStart = { model.startPreparedGoogle(client, image, it, gateway) })
                }
            } }
            compose.onNodeWithText(text(R.string.provider_google)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.google_submit)).performScrollTo().assertIsNotEnabled()
            compose.onNodeWithText(text(R.string.google_prepare)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.google_rights)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.google_accept)).assertIsNotEnabled()
            compose.onNodeWithText(text(R.string.google_send)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.google_accept)).performClick()
            compose.runOnIdle { assertEquals(0, posts) }
            compose.onNodeWithText(text(R.string.google_submit)).performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithText(text(R.string.google_submit)).assertIsNotEnabled()
            compose.runOnIdle {
                assertEquals(0, posts); assertNotNull(captured); captured!!.requireConsent()
                releaseUpload.complete(Unit)
            }
            compose.waitUntil(5_000) { model.state.phase == UploadPhase.SUCCEEDED }
            compose.runOnIdle {
                assertEquals(1, posts); assertArrayEquals(byteArrayOf(1, 2, 3), sent.toByteArray())
                assertEquals(UploadPhase.SUCCEEDED, model.state.phase)
                captured!!.requireConsent()
                model.clearGoogleConsent()
                assertThrows(GoogleConsentException::class.java) { captured!!.requireConsent() }
            }
            val label = InstrumentationRegistry.getInstrumentation().targetContext
                .getString(R.string.recognition_model, "controlled-result")
            compose.onAllNodesWithText(label).assertCountEquals(1)
            compose.onNodeWithText(text(R.string.google_submit)).assertIsNotEnabled()
        } finally { compose.runOnIdle { model.clear(); client.forget() } }
    }
}
