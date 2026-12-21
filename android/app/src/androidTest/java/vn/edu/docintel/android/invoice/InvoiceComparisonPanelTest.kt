package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Controlled full-table comparison; native HTTP CAS is verified separately. */
class InvoiceComparisonPanelTest {
    @get:Rule val compose = createComposeRule()
    @Test fun serverHeaderAndRawNullAreVisibleBeforeManualServerAdoption() {
        val raw = InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() }
        val initial = ReviewJson.snapshot(raw)
        val wire = JSONObject(String(raw, Charsets.UTF_8))
        wire.getJSONObject("review").put("revision", initial.revision + 1)
        val header = wire.getJSONObject("review").getJSONObject("invoice_edits").getJSONObject("header")
        header.put("buyer_name", JSONObject().put("is_reviewed", true).put("reviewed_value", "REMOTE-REVISION-2"))
        header.put("buyer_address", JSONObject().put("is_reviewed", true).put("reviewed_value", JSONObject.NULL))
        val latest = ReviewJson.snapshot(wire.toString().toByteArray())
        var fresh = initial; var writes = 0
        val port = object : ReviewGateway {
            override fun verify() { }
            override suspend fun load() = fresh
            override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot = error("legacy write")
            override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot = error("legacy confirm")
            override suspend fun export(base: ReviewSnapshot): ByteArray = error("export")
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                writes++; throw ReviewHttpException(409)
            }
        }
        val model = ReviewViewModel()
        try {
            compose.runOnUiThread { model.bind("owner", initial.target, port) }
            compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) { ReviewPanel(model) { fail("export") } } } }
            compose.waitUntil(5000) { model.state.snapshot != null && !model.state.busy }
            compose.runOnIdle { model.addInvoiceRow(); fresh = latest; model.save(initial.confirmed) }
            compose.waitUntil(5000) { model.state.comparison != null && !model.state.busy }
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.onNodeWithText(context.getString(vn.edu.docintel.android.R.string.invoice_revision_raw_server, "REMOTE-REVISION-2")).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(context.getString(vn.edu.docintel.android.R.string.invoice_revision_raw_server, "null")).performScrollTo().assertIsDisplayed()
            assertEquals(initial.revision, model.state.snapshot!!.revision)
            compose.onNodeWithTag("review-use-server").performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(latest, model.state.snapshot); assertFalse(model.state.dirty)
                assertEquals(1, writes)
            }
        } finally { compose.runOnUiThread { model.clear() } }
    }
}
