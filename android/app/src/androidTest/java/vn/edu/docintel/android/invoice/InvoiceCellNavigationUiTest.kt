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
class InvoiceCellNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var reads = 0
    private var writes = 0
    private lateinit var model: ReviewViewModel
    private lateinit var snapshot: ReviewSnapshot
    private lateinit var gateway: ReviewGateway

    private fun start(count: Int = 2) {
        compose.invoiceEditorProfile()
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() }
        val base = ReviewJson.snapshot(bytes)
        val invoice = base.invoice!!
        val source = invoice.machine.rows.first()
        val rows = (0 until count).map { index ->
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

    private fun move(backwards: Boolean = false) = compose.onNodeWithTag(if (backwards) "invoice-cell-previous" else "invoice-cell-next").performScrollTo().performClick()
    private fun input(row: String, column: String) = compose.onNodeWithTag("edit-invoice:$row:$column")

    @Test fun traversalPreservesRawInputSelectionAndNeverWrites() {
        start()
        val first = snapshot.invoice!!.rows.first().rowId
        move()
        input(first, "product_code").assertIsFocused().assertIsDisplayed().performTextReplacement("001")
        input(first, "product_code").performTextInputSelection(androidx.compose.ui.text.TextRange(1, 2))
        val before = model.state
        move(); input(first, "product_name").assertIsFocused().assertIsDisplayed()
        move(true); input(first, "product_code").assertIsFocused().assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("001")))
        assertEquals(androidx.compose.ui.text.TextRange(1, 2), input(first, "product_code").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange])
        compose.runOnIdle { assertSame(before, model.state); assertEquals(1, reads); assertEquals(0, writes) }
        repeat(3) { move() }
        input(first, "quantity").assertIsFocused().performTextReplacement("1.5")
        val draft = model.state.invoiceDraft
        move(); move(true)
        input(first, "quantity").assertIsFocused().assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("1.5")))
        compose.runOnIdle { assertSame(draft, model.state.invoiceDraft); assertEquals(0, writes) }
    }

    @Test fun virtualizedRowsScrollInBothDirectionsAndStopAtBoundaries() {
        start(200)
        val rows = snapshot.invoice!!.rows
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
        compose.onNodeWithTag("invoice-search-previous").performScrollTo().performClick()
        input(rows.last().rowId, "product_code").assertIsFocused().assertIsDisplayed()
        val before = model.state
        move(true)
        input(rows[198].rowId, "line_amount").assertIsFocused().assertIsDisplayed()
        move()
        input(rows.last().rowId, "product_code").assertIsFocused().assertIsDisplayed()
        repeat(6) { move() }
        input(rows.last().rowId, "line_amount").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("invoice-cell-next").assertIsNotEnabled()
        compose.runOnIdle { assertSame(before, model.state); assertEquals(1, reads); assertEquals(0, writes) }
    }

    @Test fun deletionUndoClearDiscardAndRecreationInvalidateTransientTargets() {
        start()
        val first = snapshot.invoice!!.rows.first().rowId
        move(); input(first, "product_code").performTextReplacement("000")
        val stale = compose.onNodeWithTag("invoice-cell-next").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle { model.removeInvoiceRow(first); stale() }
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.runOnIdle { model.invoiceUndoAction()() }
        move(); input(first, "product_code").assertIsFocused().assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("000")))
        val draft = model.state.invoiceDraft
        compose.activityRule.scenario.recreate(); show()
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.runOnIdle { assertSame(draft, model.state.invoiceDraft) }
        compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
        compose.onNodeWithTag("invoice-search-clear").performScrollTo().performClick()
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.runOnIdle { model.discard() }
        move(); input(first, "product_code").assertIsFocused()
        compose.runOnIdle { assertFalse(model.state.dirty); assertEquals(0, writes) }
        val old = compose.onNodeWithTag("invoice-cell-next").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle { model.pause(); old() }
        compose.onNodeWithTag("invoice-cell-next").assertDoesNotExist()
        compose.runOnIdle { model.bind("new-owner:new-backend", snapshot.target, gateway) }
        compose.waitUntil(10000) { model.state.accessVerified && !model.state.busy }
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.runOnIdle { old(); assertEquals(0, writes) }
    }

    @Test fun emptyTableHasNoNavigationTarget() {
        start(0)
        compose.onNodeWithTag("invoice-cell-next").assertIsNotEnabled()
        compose.onNodeWithTag("invoice-cell-previous").assertIsNotEnabled()
        compose.runOnIdle { assertFalse(model.state.dirty); assertEquals(0, writes) }
    }

    @Test fun nextAfterClearWhenFirstCodeWasFocused() {
        start(2)
        val first = snapshot.invoice!!.rows.first().rowId
        compose.runOnIdle { model.editInvoice(InvoiceAddress("quantity", first), "0.5") }
        val before = model.state
        val payload = InvoiceReviewRequests.save(snapshot, before.draft, before.invoiceDraft)
        compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
        compose.onNodeWithTag("invoice-search-next").performScrollTo().performClick()
        input(first, "product_code").assertIsFocused()
        compose.onNodeWithTag("invoice-search-clear").performScrollTo().performClick()
        move()
        input(first, "product_code").assertIsFocused()
        move()
        input(first, "product_name").assertIsFocused().assertIsDisplayed()
        compose.runOnIdle {
            assertSame(before, model.state)
            assertArrayEquals(payload, InvoiceReviewRequests.save(snapshot, model.state.draft, model.state.invoiceDraft))
            assertEquals(1, reads); assertEquals(0, writes)
        }
    }

    @Test fun softwareKeyboardAndDecimalInputFollowTheFocusedCell() {
        start(1)
        val row = snapshot.invoice!!.rows.single().rowId
        move(); input(row, "product_code").performClick().performTextClearance()
        input(row, "product_code").performTextInput("001")
        compose.waitUntil(10000) {
            androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
        }
        repeat(3) { move() }
        input(row, "quantity").assertIsFocused().assertIsDisplayed().performTextClearance()
        input(row, "quantity").performTextInput("1.5")
        val before = model.state
        move(); input(row, "unit_price").assertIsFocused().assertIsDisplayed()
        move(true); input(row, "quantity").assertIsFocused().assertIsDisplayed()
        compose.runOnIdle {
            assertSame(before, model.state)
            assertEquals("1.5", model.state.invoiceDraft!!.rows.single().cells.getValue("quantity").reviewedValue)
            assertEquals("001", model.state.invoiceDraft!!.rows.single().cells.getValue("product_code").reviewedValue)
            assertEquals(0, writes)
        }
        if (InstrumentationRegistry.getArguments().getString("cellNavigationScreenshot") == "true") {
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            try {
                InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("cell-navigation.png").outputStream().use {
                    assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }
    }
}
