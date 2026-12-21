package vn.edu.docintel.android.recognition

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.invoice.InvoiceExportApp
import vn.edu.docintel.android.invoice.InvoiceExportHttpSession

/** Actual Android UI/HTTP/auth/SQLite, explicitly seeded engine identities; never OCR. */
class NativeLocalEngineHistoryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun persistedV1V2AndHistoricalEngineLabelsSurviveRecreationWithoutWrites() {
        InvoiceExportHttpSession().use { http ->
            val before = http.stats()
            val v1 = RunRecognition.fromDocument(runBlocking { http.detail("a".repeat(32)) }.sourceDocument!!)
            assertEquals(LocalEngine.TESSERACT, v1.recordedLocalEngine)
            val app = InvoiceExportApp(compose); app.open()
            compose.onNodeWithText("Engine Local thực tế: PaddleOCR").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Phiên bản engine được ghi nhận: 3.4.0").assertExists()
            compose.onNodeWithTag("history-open").performScrollTo().performClick()
            fun historical() = compose.onNode(hasText("Engine Local thực tế: Tesseract") and
                hasAnyAncestor(hasTestTag("history-run-${"7".repeat(32)}")))
            compose.waitUntil(15000) { runCatching { historical().fetchSemanticsNode(); true }.getOrDefault(false) }
            historical().performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Engine Local được yêu cầu: PaddleOCR (chưa xác nhận thực thi)").performScrollTo().assertIsDisplayed()
            val failedRow = hasAnyAncestor(hasTestTag("history-run-${"5".repeat(32)}"))
            compose.onNode(hasText("Engine Local được ghi nhận cho lượt thử: chưa xác định") and failedRow).performScrollTo().assertIsDisplayed()
            compose.onNode(hasText("Engine Local thực tế:", substring = true) and failedRow).assertDoesNotExist()
            compose.activityRule.scenario.recreate(); app.ready()
            compose.waitUntil(15000) { runCatching { historical().fetchSemanticsNode(); true }.getOrDefault(false) }
            historical().performScrollTo().assertIsDisplayed()
            val after = http.stats()
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            val exports = http.stats("/__invoice219/stats")
            assertEquals(0, exports.getInt("export_gets")); assertEquals(0, exports.getInt("export_events"))
            assertFalse(after.getBoolean("ocr_executed")); app.logout()
        }
    }
}
