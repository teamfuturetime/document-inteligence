package vn.edu.docintel.android.upload

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.UploadPanel

/** Real Compose + UploadViewModel, controlled gateway; no HTTP/OCR execution claim. */
class UploadRetryAdmissionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun acceptedDocumentResumesGetAfterUploadLimitShrinksWithoutAnotherPost() = exercise(true)
    @Test fun unknownAcknowledgementCannotRetryPostAfterUploadLimitShrinks() = exercise(false)

    @Test fun resumeNeedsAccessAndContextButNotANewInputAndNeverOverridesBusy() {
        val accepted = ProductDocument("d".repeat(32), "e".repeat(32), "hoa_don", "synthetic", "c".repeat(64),
            "queued", emptyList(), null, emptyMap())
        var state by mutableStateOf(UploadUiState(UploadPhase.PAUSED, accepted, canRetry = true))
        var access by mutableStateOf(true)
        var context by mutableStateOf(true)
        var retries = 0
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                UploadPanel(state, false, { _, _ -> fail("GET recovery cannot start an upload") }, { retries++ }, {}, {},
                    contextEnabled = context, isDocumentReady = { false }, resumeEnabled = access)
            }
        } }
        val resume = compose.onNodeWithText("Tiếp tục kiểm tra kết quả")
        resume.performScrollTo().assertIsEnabled()
        compose.runOnIdle { access = false }
        resume.assertIsNotEnabled()
        compose.runOnIdle { access = true; context = false }
        resume.assertIsNotEnabled()
        compose.runOnIdle { context = true; state = state.copy(phase = UploadPhase.POLLING) }
        resume.assertDoesNotExist()
        compose.runOnIdle { state = state.copy(phase = UploadPhase.PAUSED, canRetry = false) }
        resume.assertDoesNotExist()
        compose.runOnIdle { state = state.copy(canRetry = true) }
        resume.performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    private fun exercise(acknowledged: Boolean) {
        val endpoint = BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true)
        val client = SessionClient(endpoint, { _, _ ->
            val json = """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}"""
            ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")), json.toByteArray())
        }, SessionJson()).also { it.login("alpha", "synthetic-passphrase".toCharArray(), CallCancellation()) }
        val operation = UploadOperation(client.lease(), SelectedImage(Uri.parse("content://controlled/accepted"),
            "image/png", null, 2 * 1024 * 1024, "c".repeat(64)), "hoa_don", "synthetic")
        var status by mutableStateOf(BackendStatus(true, true, "session", providerMode = "tesseract",
            supportedSchemas = setOf("hoa_don@1.0.0"),
            features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" }))
        val queued = ProductDocument("d".repeat(32), "e".repeat(32), "hoa_don", "synthetic", operation.image.sha256,
            "queued", emptyList(), null, emptyMap())
        val model = UploadViewModel(deadlineMillis = 30_000, pollIntervalMillis = 10)
        var posts = 0
        var gets = 0
        val hold = CompletableDeferred<Unit>()
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation): ProductDocument {
                posts++
                client.verify(operation.lease, 0)
                checkAdmission(status, operation)
                if (!acknowledged) throw IOException("synthetic lost ACK")
                return queued
            }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument {
                client.verify(operation.lease, 0)
                assertEquals(queued.documentId, previous.documentId)
                assertEquals(queued.runId, previous.runId)
                if (++gets == 1) hold.await()
                return queued.copy(status = "succeeded")
            }
        }
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                UploadPanel(model.state, true, { _, _ -> model.bind(1, 1); model.start(operation, gateway) },
                    model::retry, model::cancel, {}, isDocumentReady = { type ->
                        UploadAdmission.ready(status, type, RecognitionProvider.LOCAL, operation.image.sizeBytes, operation.image.mimeType)
                    })
            }
        } }
        try {
            compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
            if (acknowledged) {
                compose.waitUntil(5000) { gets == 1 }
                compose.runOnIdle { model.cancel() }
                assertEquals(UploadPhase.PAUSED, model.state.phase)
                assertNotNull(model.state.result)
            } else {
                compose.waitUntil(5000) { model.state.phase == UploadPhase.ERROR }
                assertNull(model.state.result)
            }
            compose.runOnIdle { status = status.copy(maxUploadBytes = 1024 * 1024) }
            val retry = compose.onNodeWithText(if (acknowledged) "Tiếp tục kiểm tra kết quả" else "Thử lại cùng thao tác")
            if (acknowledged) {
                retry.performScrollTo().assertIsEnabled().performClick()
                compose.waitUntil(5000) { model.state.phase == UploadPhase.SUCCEEDED }
                assertEquals(2, gets)
                assertEquals(queued.documentId, model.state.result!!.documentId)
                assertEquals(queued.runId, model.state.result!!.runId)
            } else {
                retry.performScrollTo().assertIsNotEnabled().performTouchInput { click() }
                compose.runOnIdle { assertEquals(0, gets) }
            }
            assertEquals("Recovery must not start another upload", 1, posts)
        } finally {
            compose.runOnIdle { model.clear(); client.forget() }
        }
    }
}
