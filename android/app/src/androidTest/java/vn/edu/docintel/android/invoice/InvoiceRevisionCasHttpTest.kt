package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*

/** Two real authenticated clients share SQLite; only the ACK delivery tests use doubles. */
class InvoiceRevisionCasHttpTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun staleRevisionDoesOneComparisonGetAndRequiresManualResubmission() {
        InvoiceRevisionHttpSession().use { android -> InvoiceRevisionHttpSession().use { web ->
            val initial = android.detail(); val model = ReviewViewModel()
            compose.setContent { Text("Synthetic invoice CAS host") }
            try {
                compose.runOnUiThread { model.bind("owner", initial.target, android.gateway(initial.target)) }
                compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
                compose.runOnIdle { model.editInvoice(InvoiceAddress("buyer_name"), "Android local ${initial.revision}") }
                val local = model.state.invoiceDraft
                val counters = android.stats()
                val webEdits = InvoiceDraft.change(InvoiceDraft.initial(initial.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit("Web ${initial.revision}"))
                val savedByWeb = runBlocking { web.gateway(initial.target).saveInvoice(initial, emptyMap(), webEdits) }
                val reads = android.stats("/__invoice219/stats").getInt("detail_gets")
                compose.runOnIdle { model.save(reopenConfirmed = initial.confirmed) }
                compose.waitUntil(10000) { model.state.comparison != null && !model.state.busy }
                assertEquals(reads + 1, android.stats("/__invoice219/stats").getInt("detail_gets"))
                assertEquals(initial.revision, model.state.snapshot!!.revision)
                assertEquals(savedByWeb.revision, model.state.comparison!!.latest.revision)
                assertEquals(local, model.state.comparison!!.localInvoice)
                // Middleware counts write attempts, including the rejected 409.
                // SQLite revisions/events separately prove that rejection did not commit.
                assertEquals(counters.getInt("document_writes") + 2, android.stats().getInt("document_writes"))
                assertEquals(counters.getInt("revisions") + 1, android.stats().getInt("revisions"))
                assertEquals(counters.getInt("events") + 1, android.stats().getInt("events"))
                compose.runOnIdle { model.keepLocalAfterComparison() }
                assertEquals(counters.getInt("document_writes") + 2, android.stats().getInt("document_writes"))
                compose.runOnIdle { model.save(); model.save() }
                compose.waitUntil(10000) { !model.state.busy && !model.state.dirty }
                assertEquals(initial.revision + 2, model.state.snapshot!!.revision)
                assertEquals(local, android.detail().invoice!!.edits)
                val after = android.stats()
                assertEquals(counters.getInt("revisions") + 2, after.getInt("revisions"))
                assertEquals(counters.getInt("document_writes") + 3, after.getInt("document_writes"))
                assertEquals(counters.getInt("events") + 2, after.getInt("events"))
            } finally { compose.runOnUiThread { model.clear() } }
        } }
    }
}
