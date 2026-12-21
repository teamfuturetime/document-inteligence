package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.upload.DocumentValue

/** Real HTTP commit, followed by controlled ACK-delivery loss at the gateway seam.
 * This is not a claim of TCP packet loss or OCR execution. */
class InvoiceAcknowledgementHttpTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun committedPutWithLostAckRecoversByGetWithoutAnotherWrite() {
        InvoiceRevisionHttpSession().use { session ->
            val initial = session.detail(); val real = session.gateway(initial.target)
            val gateway = object : ReviewGateway by real {
                override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                    real.saveInvoice(base, changed, edits)
                    throw IOException("Controlled loss after successful HTTP PUT")
                }
            }
            val model = ReviewViewModel(); compose.setContent { Text("Synthetic save ACK host") }
            try {
                compose.runOnUiThread { model.bind("owner", initial.target, gateway) }
                compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
                val before = session.stats()
                compose.runOnIdle { model.editInvoice(InvoiceAddress("buyer_name"), "ACK-${initial.revision}"); model.save(initial.confirmed) }
                compose.waitUntil(10000) { !model.state.busy && model.state.issue == ReviewIssue.UNKNOWN_WRITE }
                assertEquals(initial.revision, model.state.snapshot!!.revision)
                assertTrue(model.state.dirty)
                compose.runOnIdle { model.save(true); model.confirm(); model.reload() }
                compose.waitUntil(10000) { model.state.comparison != null && !model.state.busy }
                assertEquals(initial.revision + 1, model.state.comparison!!.latest.revision)
                assertEquals(initial.revision, model.state.snapshot!!.revision)
                compose.runOnIdle { model.keepLocalAfterComparison() }
                assertFalse(model.state.dirty)
                assertEquals(initial.revision + 1, model.state.snapshot!!.revision)
                val after = session.stats()
                assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
                assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { compose.runOnUiThread { model.clear() } }
        }
    }
    @Test fun committedConfirmationWithLostAckIsAdoptedManuallyWithoutReplay() {
        InvoiceRevisionHttpSession().use { session ->
            val original = session.detail(); val real = session.gateway(original.target)
            val initial = runBlocking { real.saveInvoice(original,
                mapOf("invoice_number" to ReviewDecision(true, DocumentValue.Text("ACK-${original.revision}"))), InvoiceEdits(emptyMap(), emptyList())) }
            assertTrue(initial.valid)
            val gateway = object : ReviewGateway by real {
                override suspend fun confirmInvoice(base: ReviewSnapshot): ReviewSnapshot {
                    real.confirmInvoice(base)
                    throw IOException("Controlled loss after successful HTTP confirmation")
                }
            }
            val model = ReviewViewModel(); compose.setContent { Text("Synthetic confirmation ACK host") }
            try {
                compose.runOnUiThread { model.bind("owner", initial.target, gateway) }
                compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
                val before = session.stats()
                compose.runOnIdle { model.confirm() }
                compose.waitUntil(10000) { !model.state.busy && model.state.issue == ReviewIssue.UNKNOWN_WRITE }
                assertFalse(model.state.snapshot!!.confirmed)
                compose.runOnIdle { model.confirm(); model.save(); model.reload() }
                compose.waitUntil(10000) { model.state.comparison != null && !model.state.busy }
                assertTrue(model.state.comparison!!.latest.confirmed)
                assertFalse(model.state.snapshot!!.confirmed)
                compose.runOnIdle { model.useServerAfterComparison() }
                assertTrue(model.state.snapshot!!.confirmed); assertFalse(model.state.dirty)
                val after = session.stats()
                assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
                assertEquals(before.getInt("revisions"), after.getInt("revisions"))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { compose.runOnUiThread { model.clear() } }
        }
    }
}
