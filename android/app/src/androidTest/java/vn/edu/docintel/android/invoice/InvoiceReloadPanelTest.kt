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
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.ReviewPanel

class InvoiceReloadPanelTest {
    @get:Rule val compose = createComposeRule()
    @Test fun cleanV2AdoptsServerRevisionAndReprocessWithoutWriting() {
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() }
        fun detail(revision:Long, value:String, run:String?=null):ReviewSnapshot {
            val root=JSONObject(String(bytes,Charsets.UTF_8))
            root.getJSONObject("review").put("revision",revision)
            val edit=JSONObject().put("is_reviewed",true).put("reviewed_value",value)
            root.getJSONObject("review").getJSONObject("invoice_edits").getJSONObject("header").put("buyer_name",edit)
            if(run!=null) {
                root.getJSONObject("run").put("run_id",run)
                root.put("latest_run_id",run)
            }
            return ReviewJson.snapshot(root.toString().toByteArray())
        }
        var fresh=detail(1,"before")
        var writes=0
        val port=object:ReviewGateway {
            override fun verify() {}
            override suspend fun load()=fresh
            override suspend fun save(base:ReviewSnapshot,changed:Map<String,ReviewDecision>):ReviewSnapshot { writes++;error("write") }
            override suspend fun confirm(base:ReviewSnapshot):ReviewSnapshot {writes++;error("write")}
            override suspend fun export(base:ReviewSnapshot):ByteArray {writes++;error("write")}
        }
        val model=ReviewViewModel()
        compose.runOnUiThread {model.bind("owner",fresh.target,port)}
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {ReviewPanel(model) {fail("export")}} } }
        compose.waitUntil(5000) {model.state.snapshot!=null&&!model.state.busy}
        for ((revision,value,run) in listOf(Triple(2L,"after",null),Triple(1L,"new-run","f".repeat(32)))) {
            compose.runOnIdle {fresh=detail(revision,value,run);model.reload()}
            compose.waitUntil(5000) {model.state.snapshot?.invoice?.header?.get("buyer_name")==vn.edu.docintel.android.upload.DocumentValue.Text(value)}
            compose.onNodeWithTag("invoice:buyer_name").performScrollTo().assert(hasText(InstrumentationRegistry.getInstrumentation().targetContext.getString(vn.edu.docintel.android.R.string.invoice_v2_effective,value)))
            compose.runOnIdle {
                assertEquals(revision,model.state.snapshot!!.revision)
                assertFalse(model.state.needsComparison)
                assertEquals(fresh.target,model.state.snapshot!!.sourceDocument?.let {ReviewTarget(it.documentId,it.runId,it.sha256,it.documentType)})
                // #224 allows an explicit typed confirmation, not a write from reload.
                assertFalse(model.state.dirty); assertFalse(model.state.canSave)
                assertThrows(IllegalArgumentException::class.java) { ReviewRequests.revision(model.state.snapshot!!) }
                assertNull(model.prepareExport());assertEquals(0,writes)
            }
        }
    }
}
