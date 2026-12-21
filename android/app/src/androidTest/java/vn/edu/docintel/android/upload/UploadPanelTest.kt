package vn.edu.docintel.android.upload

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.UploadPanel
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.SessionUiState
import vn.edu.docintel.android.session.providersFor

class UploadPanelTest {
    @get:Rule val compose = createComposeRule()
    private fun panel(state: UploadUiState, start: (String, String) -> Unit = { _, _ -> }, retry: () -> Unit = {}) {
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { UploadPanel(state, true, start, retry, {}, {}) }
        } }
    }

    @Test fun unknownWriteOffersExplicitRetryAndDisablesANewUpload() {
        var starts = 0; var retries = 0
        panel(UploadUiState(UploadPhase.ERROR, issue = UploadIssue.CONNECTION_UNKNOWN, canRetry = true), { _, _ -> starts++ }, { retries++ })
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Thử lại cùng thao tác").performScrollTo().performClick()
        assertEquals(0, starts); assertEquals(1, retries)
    }

    @Test fun queuedStateDoesNotClaimOcrCompletion() {
        panel(UploadUiState(UploadPhase.POLLING))
        compose.onNodeWithText("Backend đã nhận ảnh; đang chờ kết quả OCR…").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("OCR đã hoàn tất").assertDoesNotExist()
    }

    @Test fun machineZeroAndMissingRemainDifferentInTheResult() {
        val fields = listOf(MachineField("total_amount", DocumentValue.Integer(0), "found"),
            MachineField("invoice_number", DocumentValue.Missing, "not_found"))
        val payload = mapOf("definitions" to listOf(mapOf("field_id" to "total_amount", "label" to "Tổng thanh toán"),
            mapOf("field_id" to "invoice_number", "label" to "Số hóa đơn")))
        panel(UploadUiState(UploadPhase.SUCCEEDED, ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64), "succeeded", fields, null, payload)))
        compose.onNodeWithText("Tổng thanh toán: 0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Số hóa đơn: Chưa đọc được").performScrollTo().assertIsDisplayed()
    }

    @Test fun changingDocumentTypeRechecksTheAdvertisedLocalSchema() {
        val status = BackendStatus(true, true, "session", providerMode = "tesseract",
            supportedSchemas = setOf("hoa_don@1.0.0"),
            features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
        val starts = mutableListOf<String>()
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                UploadPanel(UploadUiState(), true, { type, _ -> starts.add(type) }, {}, {}, {},
                    isDocumentReady = { status.providersFor(it).local })
            }
        } }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Đơn đề nghị").performScrollTo().performClick()
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Hóa đơn").performScrollTo().performClick()
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
        assertEquals(listOf("hoa_don"), starts)
    }

    @Test fun googleAvailabilityDoesNotEnableLocalUploadOrSurviveUnverifiedSession() {
        var access by mutableStateOf(SessionUiState(configured = true, verified = true, ownerId = "a".repeat(32),
            backend = BackendStatus(true, false, "session", geminiModel = "gemini-example", googleMetadataComplete = true,
                supportedSchemas = setOf("hoa_don@2.0.0"))))
        var starts = 0
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                UploadPanel(UploadUiState(), true, { _, _ -> starts++ }, {}, {}, {},
                    isDocumentReady = { access.providersFor(it).local })
            }
        } }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            assertTrue(access.providersFor("hoa_don").google)
            access = access.copy(backend = access.backend!!.copy(ocrReady = true, providerMode = "tesseract",
                supportedSchemas = access.backend!!.supportedSchemas + "hoa_don@1.0.0"))
        }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            access = access.copy(backend = access.backend!!.copy(
                features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" }))
        }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsEnabled()
        compose.runOnIdle { access = access.copy(verified = false) }
        compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().assertIsNotEnabled()
        assertEquals(0, starts)
    }
}
