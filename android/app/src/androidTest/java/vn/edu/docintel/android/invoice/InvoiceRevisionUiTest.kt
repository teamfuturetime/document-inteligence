package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.ui.*

/** Native Compose panel + actual FastAPI/session/SQLite synthetic data; no OCR. */
class InvoiceRevisionUiTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(120)).around(compose)

    @Test fun explicitSaveThenConfirmPreservesDraftAcrossRecreationAndMatchesServer() {
        compose.invoiceEditorProfile()
        val base = requireNotNull(InstrumentationRegistry.getArguments().getString("invoice224BaseUrl"))
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
        client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
        val lease = client.lease(); val http = ReviewHttp(endpoint, client, lease)
        fun load(): ReviewSnapshot {
            val bytes = http.exchange("GET", http.uri("/api/v1/documents/" + "8".repeat(32)), byteArrayOf(), CallCancellation())
            return try { ReviewJson.snapshot(bytes) } finally { bytes.fill(0) }
        }
        fun stats() = JSONObject(java.net.URL(base + "/__library/stats").readText())
        val initial = load(); val before = stats()
        val model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
        fun show() = compose.activityRule.scenario.onActivity { activity -> activity.setContent {
            DocumentIntelligenceTheme(darkTheme = InstrumentationRegistry.getArguments().getString("editorTheme") == "dark") {
                androidx.compose.material3.Surface { Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                    ReviewPanel(model) { fail("V2 export must remain unavailable") }
                } }
            }
        } }
        try {
            compose.runOnUiThread { model.bind("owner", initial.target, AndroidReviewGateway(endpoint, client, lease, initial.target)) }
            show(); compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
            val text = "Synthetic UI buyer ${initial.revision}"
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().performTextReplacement(text)
            compose.activityRule.scenario.recreate(); show()
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().assertTextContains(text)
            compose.onNodeWithTag("review-confirm").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("review-save").performScrollTo().assertIsEnabled().performClick()
            if (initial.confirmed) compose.onNodeWithTag("review-dialog-accept").performClick()
            compose.waitUntil(10000) { !model.state.busy && model.state.snapshot?.revision == initial.revision + 1 }
            compose.onNodeWithTag("review-confirm").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("review-dialog-accept").performClick()
            compose.waitUntil(10000) { !model.state.busy && model.state.snapshot?.confirmed == true }
            compose.runOnIdle {
                assertFalse(model.state.dirty); assertEquals(initial.revision + 1, model.state.snapshot!!.revision)
                assertFalse(model.state.canExport)
                val view = compose.activity.window.decorView
                val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                try { view.draw(android.graphics.Canvas(image)); compose.activity.cacheDir.resolve("invoice-revision-actions.png").outputStream().use {
                    image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                } } finally { image.recycle() }
            }
            val persisted = load(); assertTrue(persisted.confirmed)
            assertEquals(text, persisted.invoice!!.edits!!.header.getValue("buyer_name").reviewedValue)
            assertEquals(initial.revision + 1, persisted.revision)
            val after = stats()
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("document_writes") + 2, after.getInt("document_writes"))
        } finally { compose.runOnUiThread { model.clear() }; client.logout(CallCancellation()) }
    }
}
