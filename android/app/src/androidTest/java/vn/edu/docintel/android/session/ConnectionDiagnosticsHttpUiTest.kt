package vn.edu.docintel.android.session

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import java.net.URI
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.MainActivity

/** Actual app screen + HTTP/auth/SQLite; operational Paddle metadata is controlled/noOCR. */
class ConnectionDiagnosticsHttpUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun model() = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    private fun <T> main(block: () -> T): T {
        var result: Any? = null; compose.runOnUiThread { result = block() }
        @Suppress("UNCHECKED_CAST") return result as T
    }
    private fun ready() = compose.waitUntil(15000) { main { model().state.verified && !model().state.busy } }
    private fun stats(base: String) = URL(base + "/__library/stats").openConnection().run {
        connectTimeout = 5000; readTimeout = 5000
        getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }
    private fun capture(name: String) {
        // Let the system Dialog entrance/scroll animation settle before recording an image.
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(500, 3000)
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try { compose.activity.cacheDir.resolve("diagnostics289-$name.png").outputStream().use {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        } } finally { bitmap.recycle() }
    }
    @Test fun actualScreenRefreshAndLogoutKeepDocumentCountersUnchanged() {
        val base = requireNotNull(InstrumentationRegistry.getArguments().getString("diagnosticsBaseUrl"))
        require(URI(base).host == "10.0.2.2")
        main { model().configure(ConnectionSettings(base, "http://localhost:5173")) }; ready()
        main { model().login("alpha", "synthetic-passphrase-96".toCharArray()) }; ready()
        main { model().refresh() }; ready()
        val before = stats(base)
        try {
            compose.onNodeWithTag("diagnostics-open").performScrollTo().performClick()
            compose.onNodeWithTag("diagnostics-profile").performScrollTo().assertTextEquals("PaddleOCR").assertIsDisplayed()
            capture("verified")
            val previous = main { model().state.diagnostics }
            compose.onNodeWithTag("diagnostics-refresh").performClick()
            compose.waitUntil(15000) { main { model().state.verified && !model().state.busy && model().state.diagnostics != null && model().state.diagnostics !== previous } }
            compose.onNodeWithTag("diagnostics-max-bytes").performScrollTo().assertTextEquals("5242880 byte").assertIsDisplayed()
            main { model().logout(); assertNull(model().state.diagnostics) }; ready()
            compose.onNodeWithTag("diagnostics-backend-version").performScrollTo().assertTextEquals("Không rõ / chưa có dữ liệu")
            compose.onNodeWithTag("diagnostics-profile").assertTextEquals("Không rõ / chưa có dữ liệu")
            capture("unverified")
            compose.onNodeWithTag("diagnostics-close").performClick()
            val after = stats(base)
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertFalse(after.getBoolean("ocr_executed"))
        } finally { main { model().disconnect() } }
    }

    @Test fun stoppedActivityDropsSnapshotAndResumedScreenUsesReplacementBackendOnly() {
        val args = InstrumentationRegistry.getArguments()
        val first = requireNotNull(args.getString("diagnosticsBaseUrl"))
        val second = requireNotNull(args.getString("diagnosticsUnavailableBaseUrl"))
        require(first != second && listOf(first, second).all { URI(it).host == "10.0.2.2" })
        val session = main { model() }
        val before = mapOf(first to stats(first), second to stats(second))
        try {
            main { session.configure(ConnectionSettings(first, "http://localhost:5173")) }; ready()
            val original = main { requireNotNull(session.state.verifiedDiagnostics()) }
            compose.onNodeWithTag("diagnostics-open").performScrollTo().performClick()
            compose.onNodeWithTag("diagnostics-ready").performScrollTo().assertTextEquals("Sẵn sàng")

            // Exercise SessionPanel's real ON_STOP observer, not model.background().
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                assertFalse(session.state.verified)
                assertNull(session.state.diagnostics)
                assertNull(session.state.verifiedDiagnostics())
            }
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            ready()
            main { assertNotSame(original, requireNotNull(session.state.verifiedDiagnostics())) }
            compose.onNodeWithTag("diagnostics-ready").performScrollTo().assertTextEquals("Sẵn sàng")

            main {
                session.configure(ConnectionSettings(second, "http://localhost:5173"))
                assertNull(session.state.diagnostics)
                assertNull(session.state.verifiedDiagnostics())
            }; ready()
            main { assertFalse(requireNotNull(session.state.verifiedDiagnostics()).ready) }
            compose.onNodeWithTag("diagnostics-ready").performScrollTo().assertTextEquals("Chưa sẵn sàng")
            compose.onNodeWithTag("diagnostics-ocr-ready").performScrollTo().assertTextEquals("Chưa sẵn sàng")
            compose.onNodeWithTag("diagnostics-close").performClick()
            for ((base, counts) in before) {
                val after = stats(base)
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes"))
                    assertEquals(key, counts.getInt(key), after.getInt(key))
                assertFalse(after.getBoolean("ocr_executed"))
            }
        } finally {
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            main { session.disconnect() }
        }
    }
}
