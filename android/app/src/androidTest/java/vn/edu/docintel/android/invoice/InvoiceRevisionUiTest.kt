package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Native Compose panel + actual FastAPI/session/SQLite synthetic data; no OCR. */
class InvoiceRevisionUiTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(120)).around(compose)

    @Test fun explicitSaveThenConfirmPreservesDraftAcrossRecreationAndMatchesServer() {
        compose.invoiceEditorProfile()
        InvoiceRevisionHttpSession().use { session ->
        val initial = runBlocking {
            val draft = session.prepareDraft("UI")
            session.gateway(draft.target).confirmInvoice(draft)
        }
        val before = session.stats()
        val model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
        fun show() = compose.activityRule.scenario.onActivity { activity -> activity.setContent {
            DocumentIntelligenceTheme(darkTheme = InstrumentationRegistry.getArguments().getString("editorTheme") == "dark") {
                androidx.compose.material3.Surface { Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                    ReviewPanel(model) { fail("Save/confirm must not trigger an export") }
                } }
            }
        } }
        try {
            compose.runOnUiThread { model.bind("owner", initial.target, session.gateway(initial.target)) }
            show(); compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
            val text = "Synthetic UI buyer ${initial.revision}"
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().performTextReplacement(text)
            val orientation = compose.activity.resources.configuration.orientation
            val requestedOrientation = compose.activity.requestedOrientation
            val rotated = if (orientation == Configuration.ORIENTATION_PORTRAIT) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
            compose.runOnUiThread { compose.activity.requestedOrientation = if (rotated == Configuration.ORIENTATION_LANDSCAPE)
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            compose.waitUntil(10000) { compose.activity.resources.configuration.orientation == rotated }
            show()
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().assertTextContains(text)
            compose.runOnIdle { assertTrue(model.state.dirty); assertEquals(initial.revision, model.state.snapshot!!.revision) }
            assertEquals(before.getInt("document_writes"), session.stats().getInt("document_writes"))
            compose.runOnUiThread { compose.activity.requestedOrientation = requestedOrientation }
            compose.waitUntil(10000) { compose.activity.resources.configuration.orientation == orientation }
            show()
            compose.activityRule.scenario.recreate(); show()
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().assertTextContains(text)
            compose.onNodeWithTag("review-confirm").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("review-save").performScrollTo().assertIsEnabled().performClick()
            val cancel = compose.activity.getString(vn.edu.docintel.android.R.string.review_cancel)
            if (initial.confirmed) {
                compose.onNodeWithText(cancel).performClick()
                compose.runOnIdle { assertTrue(model.state.dirty); assertEquals(initial.revision, model.state.snapshot!!.revision) }
                assertEquals(before.getInt("document_writes"), session.stats().getInt("document_writes"))
                compose.onNodeWithTag("review-save").performScrollTo().performClick()
                compose.onNodeWithTag("review-dialog-accept").performClick()
            }
            compose.waitUntil(10000) { !model.state.busy && model.state.snapshot?.revision == initial.revision + 1 }
            compose.onNodeWithTag("review-confirm").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithText(cancel).performClick()
            compose.runOnIdle { assertFalse(model.state.snapshot!!.confirmed); assertFalse(model.state.dirty) }
            assertEquals(before.getInt("document_writes") + 1, session.stats().getInt("document_writes"))
            compose.onNodeWithTag("review-confirm").performScrollTo().performClick()
            compose.onNodeWithTag("review-dialog-accept").performClick()
            compose.waitUntil(10000) { !model.state.busy && model.state.snapshot?.confirmed == true }
            compose.runOnIdle {
                assertFalse(model.state.dirty); assertEquals(initial.revision + 1, model.state.snapshot!!.revision)
                assertTrue(model.state.canExport)
                assertNull(model.state.exported)
                assertFalse(model.hasPendingExport)
                val view = compose.activity.window.decorView
                val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                try { view.draw(android.graphics.Canvas(image)); compose.activity.cacheDir.resolve("invoice-revision-actions.png").outputStream().use {
                    image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                } } finally { image.recycle() }
            }
            val persisted = session.detail(); assertTrue(persisted.confirmed)
            assertEquals(text, persisted.invoice!!.edits!!.header.getValue("buyer_name").reviewedValue)
            assertEquals(initial.revision + 1, persisted.revision)
            val after = session.stats()
            assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
            assertEquals(before.getInt("document_writes") + 2, after.getInt("document_writes"))
        } finally { compose.runOnUiThread { model.clear() } }
        }
    }
}
