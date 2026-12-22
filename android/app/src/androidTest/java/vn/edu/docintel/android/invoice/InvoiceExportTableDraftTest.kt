package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Actual app editor/HTTP data: changing only a table cell must close every export entry point. */
class InvoiceExportTableDraftTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(120)).around(compose)
    @Test fun tableOnlyDraftCannotLaunchExportAndExplicitDiscardRestoresThePersistedValue() {
        InvoiceExportHttpSession().use { http ->
            val base = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose); app.open()
            val row = requireNotNull(base.invoice).rows.first().rowId
            val before = http.stats(); val counts = http.stats("/__invoice219/stats")
            compose.onNodeWithTag("edit-invoice:$row:quantity").performScrollTo().performTextReplacement("9.75")
            compose.onNodeWithTag("review-export").performScrollTo().assertIsNotEnabled().performClick()
            app.main {
                assertTrue(app.review().state.dirty); assertTrue(app.review().state.draft.isEmpty())
                assertNotNull(app.review().state.invoiceDraft)
                assertNull(app.review().prepareExport())
                app.review().requestExport(); assertNull(app.review().exportRequest)
                assertEquals(base.revision, app.review().state.snapshot?.revision)
            }
            compose.onNodeWithTag("invoice-discard").performScrollTo().performClick()
            compose.onNodeWithTag("review-export").assertIsNotEnabled()
            compose.onNodeWithTag("invoice-discard-confirm").performClick()
            compose.onNodeWithTag("edit-invoice:$row:quantity").performScrollTo().assertTextContains("2.00")
            compose.onNodeWithTag("review-export").performScrollTo().assertIsEnabled()
            assertFalse(app.state().dirty); assertNull(app.state().exported)
            val after = http.stats()
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
            app.logout()
        }
    }
}
