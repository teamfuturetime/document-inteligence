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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Real persisted HTTP data + native Compose. Chooser callback is controlled here, not SAF evidence. */
class InvoiceExportPanelTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(120)).around(compose)

    @Test fun onlyExplicitActivationExportsAndAnyUnsavedInvoiceCellDisablesTheAction() {
        compose.invoiceEditorProfile()
        InvoiceRevisionHttpSession().use { session ->
            val initial = runBlocking {
                val draft = session.prepareDraft("ExportPanel")
                session.gateway(draft.target).confirmInvoice(draft)
            }
            val before = session.stats()
            val exportBefore = session.stats("/__invoice219/stats")
            val model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
            var activations = 0
            try {
                compose.runOnUiThread {
                    model.bind("owner", initial.target, session.gateway(initial.target))
                    compose.activity.setContent {
                        DocumentIntelligenceTheme(darkTheme = InstrumentationRegistry.getArguments().getString("editorTheme") == "dark") {
                            androidx.compose.material3.Surface {
                                Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                                    ReviewPanel(model) { activations++ }
                                }
                            }
                        }
                    }
                }
                compose.waitUntil(10000) { model.state.canExport }
                compose.onNodeWithTag("review-export").performScrollTo().assertHasClickAction().assertIsEnabled().performClick()
                compose.runOnIdle { assertEquals(1, activations); assertFalse(model.hasPendingExport) }
                compose.onNodeWithTag("edit-invoice:buyer_name").performScrollTo().performTextReplacement("Unsaved buyer")
                compose.onNodeWithTag("review-export").performScrollTo().assertIsNotEnabled().performClick()
                compose.runOnIdle { assertEquals(1, activations); assertTrue(model.state.dirty); assertEquals(initial.revision, model.state.snapshot!!.revision) }
                compose.onNodeWithTag("invoice-discard").performScrollTo().performClick()
                compose.onNodeWithTag("review-export").assertIsNotEnabled()
                compose.onNodeWithTag("invoice-discard-confirm").performClick()
                compose.onNodeWithTag("review-export").performScrollTo().assertIsEnabled()
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(exportBefore.getInt("export_gets"), session.stats("/__invoice219/stats").getInt("export_gets"))
            } finally { compose.runOnUiThread { model.clear() } }
        }
    }
}
