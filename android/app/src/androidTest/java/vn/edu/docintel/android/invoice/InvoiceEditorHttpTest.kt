package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
class InvoiceEditorHttpTest {
    @get:Rule val compose=createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun localCellEditingDoesNotChangePersistedSnapshotOrCounters() {
        compose.invoiceEditorProfile()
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
            compose.setContent {DocumentIntelligenceTheme(darkTheme=InstrumentationRegistry.getArguments().getString("editorTheme")=="dark") {androidx.compose.material3.Surface {Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {ReviewPanel(model){fail("export")}}}}}
            compose.waitUntil(10000){model.state.snapshot!=null&&!model.state.busy}
            val before=stats()
            compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().performTextReplacement("001")
            compose.runOnIdle {model.restoreInvoice(InvoiceAddress("buyer_name"))}
            compose.onNodeWithTag("edit-invoice-flat:invoice_number").performScrollTo().performClick().performTextReplacement("00042-LOCAL")
            compose.onNodeWithTag("invoice-discard").assertExists()
            compose.onNodeWithTag("review-reload").assertIsNotEnabled()
            compose.runOnIdle {
                model.addInvoiceRow()
                val row=model.state.invoiceDraft!!.rows.last().rowId
                model.editInvoice(InvoiceAddress("quantity",row),"1.5")
                assertTrue(model.state.dirty)
                assertEquals(original.revision,model.state.snapshot!!.revision)
                // Explicit Save is covered by #224; this case proves edits alone are local.
                assertTrue(model.state.canSave); assertFalse(model.state.canConfirm)
                assertNull(model.prepareExport())
            }
            val persisted=ReviewJson.snapshot(exchange("GET",path))
            assertEquals(original.revision,persisted.revision);assertEquals(original.invoice,persisted.invoice)
            val after=stats()
            for(k in listOf("documents","runs","revisions","events","document_writes"))assertEquals(k,before.getInt(k),after.getInt(k))
        } finally {compose.runOnUiThread {model.clear()};client.logout(CallCancellation())}
    }
}
