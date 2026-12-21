package vn.edu.docintel.android.recognition

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.history.*
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.ui.*
import vn.edu.docintel.android.upload.UploadUiState
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.ProductDocument

/** Native Compose behavior with controlled metadata/callbacks, not OCR or HTTP evidence. */
class LocalEnginePanelTest {
    @get:Rule val compose = createComposeRule()
    private fun run(status: String, metadata: Map<String, String>) = RunRecognition.fromWire(mapOf("metadata" to metadata), status)

    @Test fun historicalEngineRemainsTesseractWhenCurrentProfileChangesToPaddle() {
        var profile by mutableStateOf("tesseract")
        val target = HistoryTarget("a".repeat(32), "b".repeat(32), "c".repeat(64))
        val oldId = "d".repeat(32)
        fun row(id: String, engine: String, version: String) = mapOf("run_id" to id, "status" to "succeeded",
            "created_at" to "2026-12-21T00:00:00Z", "finished_at" to null,
            "metadata" to mapOf("engine" to engine, "engine_version" to version))
        val history = HistorySnapshot.fromWire(mapOf("runs" to listOf(row(oldId, "tesseract", "5.5.0"),
            row(target.latestRunId, "paddleocr", "3.4.0")), "events" to emptyList<Any>()), target)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            LocalEngineProfile(profile)
            HistoryPanel(HistoryUiState(target, true, HistoryPhase.READY, history), { fail("No open") }, {}, { fail("No refresh") })
        } } }
        compose.runOnIdle { profile = "paddleocr" }
        compose.onNodeWithText("Engine Local cấu hình: PaddleOCR").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Engine Local thực tế: Tesseract") and hasAnyAncestor(hasTestTag("history-run-$oldId"))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Phiên bản engine được ghi nhận: 5.5.0").assertExists()
        compose.onNodeWithText("Engine Local thực tế: PaddleOCR").performScrollTo().assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Engine Local thực tế: Tesseract").performScrollTo().assertIsDisplayed()
    }

    @Test fun pendingAndUnknownMetadataNeverClaimExecutionOrAnInventedVersion() {
        var value by mutableStateOf(run("queued", mapOf("engine" to "paddleocr", "engine_version" to "not-executed", "local_engine" to "paddleocr")))
        compose.setContent { DocumentIntelligenceTheme { Column { RunRecognitionPanel(value) } } }
        compose.onNodeWithText("Engine Local được yêu cầu: PaddleOCR (chưa xác nhận thực thi)").assertIsDisplayed()
        compose.onNodeWithText("Chưa có kết quả thực thi engine Local.").assertIsDisplayed()
        compose.onNodeWithText("not-executed", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Engine Local thực tế:", substring = true).assertDoesNotExist()
        for (metadata in listOf(emptyMap(), mapOf("engine" to "future-engine"))) {
            compose.runOnIdle { value = run("succeeded", metadata) }
            compose.onNodeWithText("Engine Local thực tế: chưa xác định").assertIsDisplayed()
            compose.onNodeWithText("Phiên bản engine được ghi nhận: chưa xác định").assertIsDisplayed()
            compose.onNodeWithText("future-engine", substring = true).assertDoesNotExist()
        }
        compose.runOnIdle { value = run("failed", mapOf("engine" to "paddleocr")) }
        compose.onNodeWithText("Engine Local được ghi nhận cho lượt thử: PaddleOCR").assertIsDisplayed()
        compose.onNodeWithText("Engine Local thực tế:", substring = true).assertDoesNotExist()
    }

    @Test fun selectingOrRelabelingLocalDoesNotStartUploadOrEraseGoogleChoiceSemantics() {
        var profile by mutableStateOf<String?>("paddleocr"); var changes = 0; var starts = 0
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            UploadPanel(UploadUiState(), false, { _, _ -> starts++ }, {}, {}, { changes++ }, localProfile = profile)
        } } }
        compose.onNodeWithText("Local (PaddleOCR)").assertIsSelected()
        compose.onNodeWithText("Google").performScrollTo().performClick()
        compose.onNodeWithText("Local (PaddleOCR)").performScrollTo().performClick().assertIsSelected()
        for (next in listOf("tesseract", "fixture", "unconfigured", null)) {
            compose.runOnIdle { profile = next }
            val label = if (next == "tesseract") "Local (Tesseract)" else "Local (chưa xác định)"
            compose.onNodeWithText(label).performScrollTo().assertIsSelected()
        }
        compose.runOnIdle { assertEquals(0, starts); assertEquals(2, changes) }
    }

    @Test fun googleFallbackRetainsModelAndErrorsWithoutLocalExecutionLabels() {
        val value = RunRecognition.fromWire(mapOf("metadata" to mapOf("provider" to "gemini", "model" to "fallback",
            "primary_model" to "primary", "primary_error" to "GEMINI_QUOTA")), "succeeded")
        compose.setContent { DocumentIntelligenceTheme { Column { RunRecognitionPanel(value) } } }
        compose.onNodeWithText("Model thực tế: fallback").assertIsDisplayed()
        compose.onNodeWithText("Model chính: primary").assertIsDisplayed()
        compose.onNodeWithText("Lỗi model chính: GEMINI_QUOTA").assertIsDisplayed()
        compose.onNodeWithText("Lượt xử lý bằng model dự phòng đã thành công.").assertIsDisplayed()
        compose.onNodeWithText("Engine Local", substring = true).assertDoesNotExist()
    }

    @Test fun newLocalResultHookDoesNotDuplicateExistingGoogleModelPresentation() {
        val metadata = mapOf("provider" to "gemini", "model" to "existing-google-model")
        val document = ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64),
            "succeeded", emptyList(), null, mapOf("run" to mapOf("metadata" to metadata)))
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            RunRecognitionPanel(RunRecognition.fromDocument(document))
            UploadPanel(UploadUiState(phase = UploadPhase.SUCCEEDED, result = document), false, { _, _ -> fail("No upload") }, {}, {}, {})
        } } }
        compose.onAllNodesWithText("Model thực tế: existing-google-model").assertCountEquals(1)
        compose.onNodeWithText("Engine Local", substring = true).assertDoesNotExist()
    }
}
