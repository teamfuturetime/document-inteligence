package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

class InvoiceRowLimitPanelTest {
    @get:Rule val compose=createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun twoHundredRowsRemainEditableAndRowTwoHundredOneIsRejected() {
        compose.invoiceEditorProfile()
        val bytes=InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use{it.readBytes()}
        val original=ReviewJson.snapshot(bytes);val model=ReviewViewModel()
        val requested=androidx.compose.runtime.mutableStateOf<String?>(null)
        val port=object:ReviewGateway {
            override fun verify(){}
            override suspend fun load()=original
            override suspend fun save(base:ReviewSnapshot,changed:Map<String,ReviewDecision>):ReviewSnapshot=error("write")
            override suspend fun confirm(base:ReviewSnapshot):ReviewSnapshot=error("write")
            override suspend fun export(base:ReviewSnapshot):ByteArray=error("write")
        }
        compose.runOnUiThread{model.bind("owner",original.target,port)}
        compose.setContent{DocumentIntelligenceTheme(darkTheme=InstrumentationRegistry.getArguments().getString("editorTheme")=="dark"){androidx.compose.material3.Surface{Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())){ReviewPanel(model,externalFocus=requested.value,onExternalFocusHandled={requested.value=null}){error("export")}}}}}
        compose.waitUntil(10000){model.state.snapshot!=null}
        compose.runOnIdle{repeat(200-original.invoice!!.rows.size){model.addInvoiceRow()}}
        compose.onNodeWithTag("invoice-add-row").performScrollTo().assertIsNotEnabled()
        val last=model.state.invoiceDraft!!.rows.last().rowId
        compose.runOnIdle{requested.value="invoice:$last:product_code"}
        compose.waitUntil(10000){compose.onAllNodesWithTag("edit-invoice:$last:product_code").fetchSemanticsNodes().size==1}
        compose.onNodeWithTag("edit-invoice:$last:product_code").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("edit-invoice:$last:product_code").performScrollTo().performTextReplacement("001")
        compose.runOnIdle {
            assertEquals("001",model.state.invoiceDraft!!.rows.last().cells.getValue("product_code").reviewedValue)
            model.addInvoiceRow();assertEquals(200,model.state.invoiceDraft!!.rows.size)
            assertEquals(ReviewIssue.INVALID_EDIT,model.state.issue)
            model.removeInvoiceRow(model.state.invoiceDraft!!.rows.first().rowId)
            assertEquals(last,model.state.invoiceDraft!!.rows.last().rowId)
            assertEquals(original.invoice!!.machine,model.state.snapshot!!.invoice!!.machine)
        }
        compose.onNodeWithTag("invoice-add-row").performScrollTo().assertIsEnabled()
        compose.runOnIdle {
            model.state.invoiceDraft!!.rows.map{it.rowId}.forEach{model.removeInvoiceRow(it)}
            assertTrue(model.state.invoiceDraft!!.rows.isEmpty())
        }
        compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(vn.edu.docintel.android.R.string.invoice_v2_empty)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("invoice-add-row").performScrollTo().performClick()
        compose.runOnIdle{assertEquals(1,model.state.invoiceDraft!!.rows.size)}
    }
}
