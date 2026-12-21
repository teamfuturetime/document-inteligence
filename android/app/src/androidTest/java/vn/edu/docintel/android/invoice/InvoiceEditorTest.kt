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
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Canonical synthetic detail, controlled gateway. No backend/OCR execution. */
class InvoiceEditorTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun textNullRestoreAndRecreationKeepLocalDraftAndMachineSeparate() {
        compose.invoiceEditorProfile()
        val bytes=InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use{it.readBytes()}
        val wire=org.json.JSONObject(String(bytes,Charsets.UTF_8))
        wire.getJSONObject("review").getJSONObject("invoice_edits").getJSONObject("header").put("buyer_name",
            org.json.JSONObject().put("is_reviewed",true).put("reviewed_value","Persisted buyer"))
        val snapshot=ReviewJson.snapshot(wire.toString().toByteArray())
        val model=ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
        var writes=0
        val requested=androidx.compose.runtime.mutableStateOf<String?>(null)
        val gateway=object:ReviewGateway {
            override fun verify(){}
            override suspend fun load()=snapshot
            override suspend fun save(base:ReviewSnapshot,changed:Map<String,ReviewDecision>):ReviewSnapshot {writes++;error("write")}
            override suspend fun confirm(base:ReviewSnapshot):ReviewSnapshot {writes++;error("write")}
            override suspend fun export(base:ReviewSnapshot):ByteArray {writes++;error("write")}
        }
        fun show()=compose.activityRule.scenario.onActivity {activity->activity.setContent {
            DocumentIntelligenceTheme(darkTheme=InstrumentationRegistry.getArguments().getString("editorTheme")=="dark") {androidx.compose.material3.Surface {Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {ReviewPanel(model, externalFocus=requested.value, onExternalFocusHandled={requested.value=null}){error("export")}}}}
        }}
        compose.runOnUiThread{model.bind("owner",snapshot.target,gateway)};show()
        compose.waitUntil(10000){model.state.snapshot!=null}
        compose.onNodeWithTag("invoice:buyer_name").performScrollTo().assert(hasText(compose.activity.getString(vn.edu.docintel.android.R.string.invoice_editor_persisted)))
        compose.runOnIdle {requested.value="invoice:buyer_name"}
        compose.onNodeWithTag("edit-invoice:buyer_name").assertIsFocused().assertIsDisplayed()
        compose.runOnIdle {assertFalse(model.state.dirty);assertEquals(0,writes)}
        compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().performClick().performTextReplacement("001")
        compose.onNodeWithTag("edit-invoice:buyer_name").assertIsDisplayed()
        compose.runOnIdle{assertTrue(model.state.dirty);assertEquals("001",model.state.invoiceDraft!!.header.getValue("buyer_name").reviewedValue)}
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val image=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            try {compose.activity.cacheDir.resolve("invoice-editor.png").outputStream().use {image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
        }
        compose.activityRule.scenario.recreate();show()
        compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().assertTextContains("001")
        compose.onNodeWithTag("edit-invoice-flat:invoice_number").performScrollTo().performClick().performTextReplacement("00042")
        compose.runOnIdle {assertEquals(vn.edu.docintel.android.upload.DocumentValue.Text("00042"),model.state.draft.getValue("invoice_number").value)}
        val first=snapshot.invoice!!.rows.first().rowId
        val second=snapshot.invoice!!.rows[1].rowId
        // Reveal the outer table before scrolling its independent virtual row viewport.
        compose.onNodeWithTag("invoice-rows").performScrollTo().performScrollToIndex(0)
        val table=compose.onNodeWithTag("invoice-v2-table")
        val horizontal=table.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange]
        table.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy){it(-horizontal.maxValue(),0f)}
        val remove=compose.onNodeWithTag("invoice-remove-$first")
        remove.performScrollTo()
        // performScrollTo handles only the nearest scroll parent; also reveal the
        // row control in the outer review page, using measured semantics bounds.
        val page=compose.onNode(hasScrollAction() and hasAnyDescendant(hasTestTag("invoice-v2-table")))
        // Offscreen boundsInRoot is clipped to Rect.Zero; use the layout position.
        val delta=remove.fetchSemanticsNode().positionInRoot.y-page.fetchSemanticsNode().positionInRoot.y
        page.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy){it(0f,delta)}
        remove.assertIsDisplayed().performClick()
        compose.runOnIdle {assertFalse("Deleted row must immediately disappear",model.state.invoiceDraft!!.rows.any{it.rowId==first})}
        compose.runOnIdle {requested.value="invoice:$second:quantity"}
        compose.onNodeWithTag("edit-invoice:$second:quantity").assertIsFocused().assertIsDisplayed().performTextReplacement("2.5")
        compose.runOnIdle {
            assertEquals(second,model.state.invoiceDraft!!.rows.first().rowId)
            assertEquals("2.5",model.state.invoiceDraft!!.rows.first().cells.getValue("quantity").reviewedValue)
            assertEquals(2,model.state.snapshot!!.invoice!!.machine.rows.size)
        }
        compose.runOnIdle {
            model.editInvoice(InvoiceAddress("buyer_name"),null)
            assertNull(model.state.invoiceDraft!!.header.getValue("buyer_name").reviewedValue)
            model.restoreInvoice(InvoiceAddress("buyer_name"))
            model.addInvoiceRow();val id=model.state.invoiceDraft!!.rows.last().rowId
            model.editInvoice(InvoiceAddress("quantity",id),"1.5")
            model.editInvoice(InvoiceAddress("product_code",id),"001")
            assertEquals(snapshot.invoice!!.machine,model.state.snapshot!!.invoice!!.machine)
            // #224 adds explicit typed writes; editing alone still must never write.
            assertTrue(model.state.canSave); assertFalse(model.state.canConfirm)
            assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(model.state.snapshot!!, model.state.draft) }
            assertThrows(IllegalArgumentException::class.java) { ReviewRequests.revision(model.state.snapshot!!) }
            assertNull(model.prepareExport());assertEquals(0,writes)
            model.discard();assertFalse(model.state.dirty)
        }
    }
}
