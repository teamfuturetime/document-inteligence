package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performScrollTo
import vn.edu.docintel.android.review.ExportFailure
import vn.edu.docintel.android.review.ExportPhase
import vn.edu.docintel.android.review.ExportFailureReason
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewIssue
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceExportChooserRevisionTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)

    @Test fun separateHttpSaveWhilePickerIsOpenInvalidatesItsOldRevisionWithoutExporting() {
        InvoiceExportHttpSession().use { http ->
            val original = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose); app.open()
            val filename = "document-${original.target.documentId}-r${original.revision}.json"
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                val wait: (Long, () -> Boolean) -> Unit = { timeout, condition -> compose.waitUntil(timeout, condition) }
                app.export(); system.await(filename, wait)
                val changed = runBlocking {
                    val edits = InvoiceDraft.change(InvoiceDraft.initial(requireNotNull(original.invoice)), InvoiceAddress("buyer_name"), InvoiceEdit("Remote saved buyer"))
                    val saved = http.gateway(original).saveInvoice(original, emptyMap(), edits)
                    http.gateway(saved).confirmInvoice(saved)
                }
                val before = http.stats(); val counts = http.stats("/__invoice219/stats")
                system.save(); app.ready()
                assertEquals(original.revision + 1, app.state().snapshot?.revision)
                assertEquals(changed.target, app.state().snapshot?.target)
                assertEquals(DocumentValue.Text("Remote saved buyer"), app.state().snapshot?.invoice?.header?.get("buyer_name"))
                assertEquals(ReviewIssue.EXPORT_CHANGED, app.state().issue)
                assertNull(app.state().exported); assertTrue(app.state().canExport)
                assertEquals(ExportFailure(ExportPhase.DOWNLOAD, ExportFailureReason.SNAPSHOT, true), app.state().exportFailure)
                compose.onNodeWithTag("review-export-file-warning").performScrollTo().assertIsDisplayed()
                val uri = system.created(filename)
                assertEquals(0, system.read(uri).size)
                val after = http.stats()
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
                app.logout()
            }
        }
    }
}
