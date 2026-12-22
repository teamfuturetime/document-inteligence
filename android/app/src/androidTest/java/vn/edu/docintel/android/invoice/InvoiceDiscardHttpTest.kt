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
/** Native Compose + real session/HTTP/SQLite synthetic seeds, no OCR. */
class InvoiceDiscardHttpTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 private lateinit var model:ReviewViewModel
 private fun show()=compose.activityRule.scenario.onActivity{activity->activity.setContent{
  DocumentIntelligenceTheme{Surface{Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())){ReviewPanel(model){error("unexpected export")}}}}
 }}
 private fun start(session:InvoiceExportHttpSession){
  compose.invoiceEditorProfile()
  // Payload cases may persist an empty table on this shared server. Restore the
  // synthetic rows explicitly before binding and before no-request baselines.
  val snapshot=kotlinx.coroutines.runBlocking { session.prepareConfirmed() }
  model=ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
  compose.runOnUiThread{model.bind("A",snapshot.target,session.gateway(snapshot))};show()
  compose.waitUntil(10000){model.state.snapshot!=null}
 }
 private fun open()=compose.onNodeWithTag("invoice-discard").performScrollTo().performClick()
 @Test fun cancelAndConfirmRestorePersistedSnapshotWithoutAnyProductRequest(){
  InvoiceExportHttpSession().use{session->
   start(session);val original=model.state.snapshot!!;val id=original.invoice!!.rows.first().rowId
   compose.runOnIdle{model.editInvoiceFlat("invoice_number","000");model.editInvoice(InvoiceAddress("buyer_name"),null);model.removeInvoiceRow(id)}
   compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
   val before=model.state;val stats=session.stats();val counts=session.stats("/__invoice219/stats")
   open();compose.onNodeWithTag("invoice-discard-cancel").performClick()
   compose.runOnIdle{assertSame(before,model.state)}
   open();compose.onNodeWithTag("invoice-discard-confirm").performClick()
   compose.runOnIdle{assertSame(original,model.state.snapshot);assertFalse(model.state.dirty);assertNull(model.state.invoiceInputError);assertFalse(model.canUndoInvoiceRow);assertNull(model.state.exported)}
   compose.onNodeWithTag("invoice-discard").assertIsNotEnabled()
   assertEquals("",compose.onNodeWithTag("invoice-search-query").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
   for(key in listOf("documents","runs","revisions","events","document_writes"))assertEquals(key,stats.getInt(key),session.stats().getInt(key))
   for(key in listOf("detail_gets","export_gets"))assertEquals(key,counts.getInt(key),session.stats("/__invoice219/stats").getInt(key))
   assertEquals(original,session.detail());compose.runOnIdle{model.clear()}
  }
 }
 @Test fun recreationAndLateDialogCannotDiscardUpdatedDraft(){
  InvoiceExportHttpSession().use{session->
   start(session)
   compose.runOnIdle{model.editInvoice(InvoiceAddress("buyer_name"),"0")}
   open();val before=model.state
   compose.activityRule.scenario.recreate();show()
   compose.onNodeWithTag("invoice-discard-confirm").assertDoesNotExist()
   compose.runOnIdle{assertSame(before,model.state)}
   open();val stale=model.invoiceDiscardAction()!!
   compose.runOnIdle{model.editInvoice(InvoiceAddress("buyer_name"),"");stale.confirm()}
   compose.onNodeWithTag("invoice-discard-confirm").assertDoesNotExist()
   compose.runOnIdle{assertTrue(model.state.dirty);assertEquals("",model.state.invoiceDraft!!.header.getValue("buyer_name").reviewedValue);model.clear()}
  }
 }
}
