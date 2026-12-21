package vn.edu.docintel.android.invoice

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*

class InvoiceExpiredSessionHttpTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun actual401ClearsInvoiceDraftAndPreventsAnyReplay() {
        InvoiceRevisionHttpSession().use { session ->
            val initial = runBlocking { session.prepareDraft("EXPIRED") }; val model = ReviewViewModel()
            compose.setContent { Text("Synthetic expired-session host") }
            try {
                compose.runOnUiThread { model.bind("owner", initial.target, session.gateway(initial.target)) }
                compose.waitUntil(10000) { model.state.snapshot != null && !model.state.busy }
                compose.runOnIdle { model.addInvoiceRow(); model.editInvoiceFlat("invoice_number", "Local expired draft") }
                val control = java.net.URL(session.base + "/__proof/expire/alpha").openConnection() as java.net.HttpURLConnection
                try {
                    control.requestMethod = "POST"; control.instanceFollowRedirects = false
                    control.connectTimeout = 5000; control.readTimeout = 5000
                    assertEquals(200, control.responseCode); control.inputStream.use { it.readBytes() }
                } finally { control.disconnect() }
                val before = session.stats()
                compose.runOnIdle { model.save() }
                compose.waitUntil(10000) { model.state.issue == ReviewIssue.AUTHENTICATION }
                assertNull(model.state.snapshot); assertFalse(model.state.dirty); assertNull(model.state.invoiceDraft)
                assertFalse(model.state.accessVerified)
                compose.runOnIdle { model.save(); model.confirm(); model.reload() }
                val after = session.stats()
                assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
                assertEquals(before.getInt("revisions"), after.getInt("revisions"))
                assertEquals(before.getInt("events"), after.getInt("events"))
            } finally { compose.runOnUiThread { model.clear() } }
        }
    }
}
