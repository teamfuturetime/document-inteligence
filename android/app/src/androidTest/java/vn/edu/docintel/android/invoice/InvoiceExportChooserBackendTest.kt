package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.session.ConnectionSettings

class InvoiceExportChooserBackendTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)
    private fun stats(base: String) = URL(base + "/__library/stats").openConnection().run {
        connectTimeout = 5000; readTimeout = 5000
        getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }
    @Test fun changingBackendWhileActualChooserIsOpenCannotSendTheOldRequestToEitherBackend() {
        InvoiceExportHttpSession().use { original ->
            val expected = runBlocking { original.prepareConfirmed() }
            val alternate = requireNotNull(InstrumentationRegistry.getArguments().getString("invoiceProofBaseUrl"))
            require(alternate != original.base && java.net.URI(alternate).host == "10.0.2.2")
            val app = InvoiceExportApp(compose); app.open()
            val filename = "document-${expected.target.documentId}-r${expected.revision}.json"
            val before = original.stats(); val otherBefore = stats(alternate); val counts = original.stats("/__invoice219/stats")
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                app.export(); system.await(filename) { timeout, condition -> compose.waitUntil(timeout, condition) }
                // Wait for the original session's ON_STOP cancellation before
                // deliberately binding and logging into the other backend.
                compose.waitUntil(15000) { app.main { compose.activity.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED } }
                app.main { app.session().configure(ConnectionSettings(alternate, "http://localhost:5173")) }
                compose.waitUntil(15000) { app.main { app.session().state.verified && !app.session().state.busy } }
                app.main { app.session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
                compose.waitUntil(15000) { app.main { app.session().state.ownerId != null && !app.session().state.busy } }
                system.save()
                compose.waitUntil(15000) { app.main {
                    app.review().exportRequest == null && app.review().state.snapshot == null && !app.review().state.busy && app.session().state.verified
                } }
                assertEquals(alternate, app.main { app.session().settings.baseUrl })
                assertNull(app.state().exported)
                val uri = system.created(filename); assertEquals(0, system.read(uri).size)
                val after = original.stats(); val otherAfter = stats(alternate)
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) {
                    assertEquals(key, before.getInt(key), after.getInt(key))
                    assertEquals(key, otherBefore.getInt(key), otherAfter.getInt(key))
                }
                assertEquals(counts.getInt("export_gets"), original.stats("/__invoice219/stats").getInt("export_gets"))
                app.logout()
            }
        }
    }
}
