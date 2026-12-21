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
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Actual native HTTP/auth/SQLite read, synthetic seeded predictions; never Google/OCR. */
class InvoiceRowSearchHttpTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun searchFocusAndClearLeavePersistedSnapshotAndAllRequestCountersUnchanged() {
        compose.invoiceEditorProfile()
        InvoiceExportHttpSession().use { session ->
            val original = session.detail()
            val model = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
            compose.runOnUiThread {
                model.bind("http-owner", original.target, session.gateway(original))
                compose.activity.setContent { DocumentIntelligenceTheme { Surface {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                        ReviewPanel(model) { error("unexpected export") }
                    }
                } } }
            }
            compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
            val state = model.state
            val stats = session.stats()
            val counts = session.stats("/__invoice219/stats")
            val matches = InvoiceRowSearch.matches(original.invoice!!, InvoiceDraft.initial(original.invoice!!), "001")
            assertEquals(2, matches.size)
            compose.onNodeWithTag("invoice-search-query").performScrollTo().performTextReplacement("001")
            compose.onNodeWithTag("invoice-search-count").assertTextEquals(compose.activity.getString(R.string.invoice_search_count, 2))
            compose.onNodeWithTag("invoice-search-next").performScrollTo().performClick()
            compose.onNodeWithTag("edit-${matches.first().evidenceKey}").assertIsFocused().assertIsDisplayed()
            compose.onNodeWithTag("invoice-search-next").performScrollTo().performClick()
            compose.onNodeWithTag("edit-${matches.last().evidenceKey}").assertIsFocused().assertIsDisplayed()
            compose.onNodeWithTag("invoice-search-clear").performScrollTo().performClick()
            compose.runOnIdle { assertSame(state, model.state); assertFalse(model.state.dirty) }
            val afterCounts = session.stats("/__invoice219/stats")
            for (key in listOf("detail_gets", "export_gets", "export_events"))
                assertEquals(key, counts.getInt(key), afterCounts.getInt(key))
            val after = session.stats()
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes"))
                assertEquals(key, stats.getInt(key), after.getInt(key))
            assertEquals(original, session.detail())
            compose.runOnIdle { model.clear() }
        }
    }
}
