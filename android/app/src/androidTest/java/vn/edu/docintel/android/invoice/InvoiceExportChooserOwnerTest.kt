package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Real owner switch while actual DocumentsUI owns the foreground; no injected result. */
class InvoiceExportChooserOwnerTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)

    @Test fun oldOwnerPickerCannotExportOrRestoreContextAfterLoginAsAnotherOwner() = verifyReplacement("beta", false)
    @Test fun loginAsTheSameOwnerStillInvalidatesTheOldChoosersSessionGeneration() = verifyReplacement("alpha", true)

    private fun verifyReplacement(username: String, sameOwner: Boolean) {
        InvoiceExportHttpSession().use { http ->
            val expected = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose); app.open()
            val owner = app.main { app.session().state.ownerId }
            val revision = app.main { app.session().ownerRevision }
            val filename = "document-${expected.target.documentId}-r${expected.revision}.json"
            val before = http.stats(); val counts = http.stats("/__invoice219/stats")
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                val wait: (Long, () -> Boolean) -> Unit = { timeout, condition -> compose.waitUntil(timeout, condition) }
                app.export(); system.await(filename, wait)
                compose.waitUntil(15000) { app.main { compose.activity.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED } }
                app.main { app.session().logout() }
                compose.waitUntil(15000) { app.main { app.session().state.ownerId == null && !app.session().state.busy } }
                app.main { app.session().login(username, "synthetic-passphrase-96".toCharArray()) }
                compose.waitUntil(15000) { app.main {
                    val current = app.session().state
                    current.ownerId != null && (if (sameOwner) current.ownerId == owner else current.ownerId != owner) && !current.busy
                } }
                app.main { assertTrue(app.session().ownerRevision > revision) }
                system.save()
                compose.waitUntil(15000) { app.main {
                    app.session().state.verified && !app.session().state.busy && app.review().exportRequest == null && !app.review().state.busy
                } }
                assertNull(app.state().snapshot); assertNull(app.state().exported)
                val uri = system.created(filename)
                assertEquals("The system may create an empty destination, but Android must not write old owner JSON", 0, system.read(uri).size)
                val after = http.stats()
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
                app.logout()
            }
        }
    }
}
