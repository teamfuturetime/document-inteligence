package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.ui.*

/** Mutates a disposable backend through an explicit web-equivalent PUT, never through Android. */
class InvoiceReloadHttpTest {
    @get:Rule val compose=createComposeRule()
    @Test fun persistedHttpSaveThenReadOnlyReloadDoesNotWriteAgain() {
        // Keep this mutable fixture separate from confirmed export/no-write fixtures.
        val base=requireNotNull(InstrumentationRegistry.getArguments().getString("invoiceReloadBaseUrl"))
        require(base!=InstrumentationRegistry.getArguments().getString("invoiceProofBaseUrl"))
        val endpoint=BackendEndpoint(base,"http://localhost:5173",true)
        val client=SessionClient(endpoint,HttpUrlConnectionTransport(endpoint),SessionJson())
        client.login("alpha","synthetic-passphrase-96".toCharArray(),CallCancellation())
        val lease=client.lease();val http=ReviewHttp(endpoint,client,lease)
        val path="/api/v1/documents/"+"8".repeat(32)
        fun exchange(method:String,path:String,body:ByteArray=byteArrayOf())=http.exchange(method,http.uri(path),body,CallCancellation())
        fun stats()=java.net.URL(base+"/__library/stats").readText().let(::JSONObject)
        val original=ReviewJson.snapshot(exchange("GET",path));val model=ReviewViewModel()
        try {
            compose.runOnUiThread {model.bind("owner",original.target,AndroidReviewGateway(endpoint,client,lease,original.target))}
            compose.setContent {DocumentIntelligenceTheme {Column(Modifier.verticalScroll(rememberScrollState())) {ReviewPanel(model){fail("export")}}}}
            compose.waitUntil(10000){model.state.snapshot!=null&&!model.state.busy}
            val raw=JSONObject(String(exchange("GET",path),Charsets.UTF_8))
            val edits=raw.getJSONObject("review").getJSONObject("invoice_edits")
            edits.getJSONObject("header").put("buyer_name",JSONObject().put("is_reviewed",true).put("reviewed_value","HTTP updated"))
            val body=JSONObject().put("run_id",original.target.runId).put("expected_revision",original.revision)
                .put("expected_status",original.status).put("fields",JSONObject()).put("invoice_edits",edits)
            val saved=ReviewJson.snapshot(exchange("PUT",path+"/review",body.toString().toByteArray()))
            assertEquals(original.revision+1,saved.revision)
            val before=stats()
            compose.runOnUiThread {model.reload()}
            compose.waitUntil(10000){model.state.snapshot?.revision==saved.revision&&!model.state.busy}
            compose.onNodeWithTag("invoice:buyer_name").performScrollTo().assert(hasText("HTTP updated",substring=true))
            compose.runOnIdle {
                assertFalse(model.state.needsComparison); assertFalse(model.state.dirty)
                assertFalse(model.state.canSave); assertNull(model.prepareExport())
            }
            val after=stats()
            for(k in listOf("documents","runs","revisions","events","document_writes"))assertEquals(k,before.getInt(k),after.getInt(k))
        } finally {compose.runOnUiThread {model.clear()};client.logout(CallCancellation())}
    }
}
