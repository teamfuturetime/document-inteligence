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
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*
/** Real authenticated HTTP/SQLite with synthetic seeds; no provider execution. */
class InvoiceUndoHttpTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 @Test fun undoSurvivesRecreationAndSaveSendsOriginalOrderedEditsWithoutAutomaticWrites() {
  compose.invoiceEditorProfile()
  InvoiceExportHttpSession().use {session->
   // Other independent cases may persist zero rows. Seed explicitly before counters.
   val original=kotlinx.coroutines.runBlocking { session.prepareConfirmed() };val model=ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
   fun show()=compose.activityRule.scenario.onActivity{activity->activity.setContent{
    DocumentIntelligenceTheme{Surface{Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())){ReviewPanel(model){error("export")}}}}
   }}
   compose.runOnUiThread{model.bind("owner",original.target,session.gateway(original))};show()
   compose.waitUntil(10000){model.state.snapshot!=null}
   val id=original.invoice!!.rows.first().rowId
   compose.runOnIdle{model.editInvoice(InvoiceAddress("buyer_name"),"Undo draft");model.editInvoice(InvoiceAddress("quantity",id),"1.5")}
   val before=model.state.invoiceDraft!!;val stats=session.stats();val counts=session.stats("/__invoice219/stats")
   compose.runOnIdle{model.removeInvoiceRow(id)}
   compose.activityRule.scenario.recreate();show()
   compose.onNodeWithTag("invoice-undo-delete").performScrollTo().assertIsEnabled().performClick()
   compose.runOnIdle{assertEquals(before,model.state.invoiceDraft);assertFalse(model.canUndoInvoiceRow)}
   compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
   compose.onNodeWithTag("invoice-search-next").performScrollTo().performClick()
   compose.onNodeWithTag("edit-invoice:$id:product_code").assertIsFocused()
   for(key in listOf("documents","runs","revisions","events","document_writes"))assertEquals(key,stats.getInt(key),session.stats().getInt(key))
   for(key in listOf("detail_gets","export_gets"))assertEquals(key,counts.getInt(key),session.stats("/__invoice219/stats").getInt(key))
   compose.runOnIdle{model.save(reopenConfirmed=true)}
   compose.waitUntil(10000){!model.state.busy&&model.state.snapshot!!.revision==original.revision+1}
   assertEquals(before,session.detail().invoice!!.edits)
   compose.runOnIdle{model.removeInvoiceRow(id)}
   val stale=model.invoiceUndoAction()
   compose.runOnIdle{model.save()}
   compose.waitUntil(10000){!model.state.busy&&model.state.snapshot!!.revision==original.revision+2}
   compose.runOnIdle{stale();assertFalse(model.canUndoInvoiceRow);assertFalse(model.state.dirty);model.clear()}
  }
 }
}
