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

class InvoiceUnicodePanelTest {
    @get:Rule val compose=createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun unicodeLimitRejectsOverflowWithoutTruncatingLocalInput() {
        compose.invoiceEditorProfile()
        val bytes=InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use{it.readBytes()}
        val original=ReviewJson.snapshot(bytes);val model=ReviewViewModel()
        val port=object:ReviewGateway {
            override fun verify(){}
            override suspend fun load()=original
            override suspend fun save(base:ReviewSnapshot,changed:Map<String,ReviewDecision>):ReviewSnapshot=error("write")
            override suspend fun confirm(base:ReviewSnapshot):ReviewSnapshot=error("write")
            override suspend fun export(base:ReviewSnapshot):ByteArray=error("write")
        }
        compose.runOnUiThread{model.bind("owner",original.target,port)}
        compose.setContent{DocumentIntelligenceTheme(darkTheme=InstrumentationRegistry.getArguments().getString("editorTheme")=="dark"){androidx.compose.material3.Surface{Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())){ReviewPanel(model){error("export")}}}}}
        compose.waitUntil(10000){model.state.snapshot!=null}
        val emoji=String(Character.toChars(0x1f600))
        val text="a".repeat(1024)+emoji.repeat(1024)
        val input=compose.onNodeWithTag("edit-invoice:buyer_name")
        input.performScrollTo().performClick().performTextReplacement(text)
        compose.runOnIdle{assertEquals(text,model.state.invoiceDraft!!.header.getValue("buyer_name").reviewedValue)}
        input.performTextReplacement(text+"x")
        compose.runOnIdle {
            assertEquals(text,model.state.invoiceDraft!!.header.getValue("buyer_name").reviewedValue)
            assertEquals(ReviewIssue.INVALID_EDIT,model.state.issue)
            assertEquals(original.invoice!!.machine,model.state.snapshot!!.invoice!!.machine)
        }
        input.assertTextContains(text)
        compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(vn.edu.docintel.android.R.string.invoice_editor_limit)).assertIsDisplayed()
    }
}
