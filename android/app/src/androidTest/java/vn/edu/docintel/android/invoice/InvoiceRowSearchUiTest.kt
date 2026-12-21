package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Native Compose/editor, canonical synthetic detail, controlled gateway (not HTTP/OCR). */
class InvoiceRowSearchUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var reads = 0
    private var writes = 0
    private lateinit var model: ReviewViewModel
    private lateinit var snapshot: ReviewSnapshot
    private lateinit var gateway: ReviewGateway

    private fun start() {
        compose.invoiceEditorProfile()
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() }
        val base = ReviewJson.snapshot(bytes)
        val invoice = base.invoice!!
        val source = invoice.machine.rows.first()
        val rows = (0 until 12).map { index ->
            InvoiceMachineRow((index + 1).toString(16).padStart(32, '0'), source.cells +
                ("product_code" to source.cells.getValue("product_code").copy(rawValue = "001",
                    normalizedValue = vn.edu.docintel.android.upload.DocumentValue.Text("001"))))
        }
        snapshot = base.copy(invoice = invoice.copy(machine = invoice.machine.copy(rows = rows),
            edits = InvoiceEdits(emptyMap(), rows.map { InvoiceEditedRow(it.rowId, emptyMap()) }),
            rows = rows.mapIndexed { index, row -> InvoiceRow(row.rowId, index + 1, row.cells.mapValues { it.value.normalizedValue }) }))
        gateway = object : ReviewGateway {
            override fun verify() {}
            override suspend fun load(): ReviewSnapshot { reads++; return snapshot }
            override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot { writes++; error("write") }
            override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot { writes++; error("write") }
            override suspend fun export(base: ReviewSnapshot): ByteArray { writes++; error("write") }
        }
        model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
        compose.runOnUiThread { model.bind("owner:backend", snapshot.target, gateway) }
        show()
        compose.waitUntil(10000) { model.state.snapshot != null }
    }

    private fun show() = compose.activityRule.scenario.onActivity { activity -> activity.setContent {
        DocumentIntelligenceTheme { Surface { Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
            ReviewPanel(model) { error("export") }
        } } }
    } }

    private fun query(text: String) {
        compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement(text)
    }

    private fun count(expected: Int) = compose.onNodeWithTag("invoice-search-count")
        .assertTextEquals(compose.activity.getString(R.string.invoice_search_count, expected))

    @Test fun duplicateMatchesJumpToOffscreenStableRowWithoutFilteringOrWriting() {
        start()
        val last = snapshot.invoice!!.rows.last().rowId
        val initial = model.state
        query("001"); count(12)
        compose.onNodeWithTag("invoice-search-previous").performScrollTo().performClick()
        compose.onNodeWithTag("edit-invoice:$last:product_code").assertIsFocused().assertIsDisplayed()
        compose.runOnIdle { assertSame(initial, model.state); assertEquals(1, reads); assertEquals(0, writes) }
        // Editing/deleting recomputes matches, but the complete ordered draft remains intact.
        compose.runOnIdle { model.editInvoice(InvoiceAddress("product_code", last), "009") }
        count(11)
        query("009"); count(1)
        compose.onNodeWithTag("invoice-search-next").performScrollTo().performClick()
        compose.onNodeWithTag("edit-invoice:$last:product_code").assertIsFocused()
        compose.runOnIdle { model.removeInvoiceRow(last) }
        count(0)
        compose.onNodeWithTag("invoice-search-next").assertIsNotEnabled()
        val draft = model.state.invoiceDraft
        compose.onNodeWithTag("invoice-search-clear").performScrollTo().performClick()
        assertEquals("", compose.onNodeWithTag("invoice-search-query").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        compose.runOnIdle {
            assertSame(draft, model.state.invoiceDraft)
            assertEquals(snapshot.invoice!!.rows.dropLast(1).map { it.rowId }, draft!!.rows.map { it.rowId })
            assertEquals(snapshot.revision, model.state.snapshot!!.revision)
            assertEquals(1, reads); assertEquals(0, writes)
        }
    }

    @Test fun recreationKeepsRamDraftButResetsQueryAndDiscardOrNewOwnerClearsSearch() {
        start()
        val row = snapshot.invoice!!.rows.first().rowId
        compose.runOnIdle { model.editInvoice(InvoiceAddress("product_name", row), "Cà\u00a0phê 😀") }
        query("CÀ PHÊ 😀"); count(1)
        val draft = model.state.invoiceDraft
        compose.activityRule.scenario.recreate(); show()
        count(0)
        compose.onNodeWithTag("invoice-search-query").performScrollTo()
        assertEquals("", compose.onNodeWithTag("invoice-search-query").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        compose.runOnIdle { assertSame(draft, model.state.invoiceDraft) }
        query("001"); count(12)
        compose.runOnIdle { model.discard() }
        count(0)
        query("001"); count(12)
        compose.runOnIdle { model.bind("new-owner:new-backend", snapshot.target, gateway) }
        compose.waitUntil(10000) { model.state.snapshot != null }
        count(0)
        compose.runOnIdle { assertFalse(model.state.dirty); assertEquals(2, reads); assertEquals(0, writes) }
    }
}
