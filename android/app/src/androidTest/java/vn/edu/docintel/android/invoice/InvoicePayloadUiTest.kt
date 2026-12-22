package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

class InvoicePayloadUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun oversizedDraftStaysRecoverableAcrossRecreationWithoutAnyHttpWrite() {
        InvoiceRevisionHttpSession().use { session ->
            val initial = runBlocking { session.prepareDraft("PAYLOAD") }
            val model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
            fun show() = compose.activityRule.scenario.onActivity { activity -> activity.setContent {
                DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) { ReviewPanel(model) { fail("export") } } }
            } }
            try {
                compose.runOnUiThread { model.bind("owner", initial.target, session.gateway(initial.target)) }
                show(); compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
                val before = session.stats()
                compose.runOnIdle {
                    repeat(12) {
                        model.addInvoiceRow()
                        model.editInvoice(InvoiceAddress("product_name", model.state.invoiceDraft!!.rows.last().rowId), "\uD840\uDC00".repeat(2048))
                    }
                    model.save()
                }
                compose.waitUntil(5000) { model.state.issue == ReviewIssue.PAYLOAD_TOO_LARGE }
                val draft = model.state.invoiceDraft
                compose.activityRule.scenario.recreate(); show()
                val message = compose.activity.getString(vn.edu.docintel.android.R.string.invoice_revision_payload_large)
                compose.onNodeWithText(message).performScrollTo().assertIsDisplayed()
                compose.runOnIdle {
                    assertEquals(draft, model.state.invoiceDraft); assertEquals(initial.revision, model.state.snapshot!!.revision)
                    assertFalse(model.state.needsComparison); assertTrue(model.state.canEditInvoice)
                }
                compose.onNodeWithTag("invoice-discard").performScrollTo().performClick()
                compose.onNodeWithTag("invoice-discard-confirm").performClick()
                compose.runOnIdle { assertFalse(model.state.dirty); assertNull(model.state.issue) }
                val after = session.stats()
                for (key in listOf("document_writes", "revisions", "events")) assertEquals(key, before.getInt(key), after.getInt(key))
            } finally { compose.runOnUiThread { model.clear() } }
        }
    }
}
