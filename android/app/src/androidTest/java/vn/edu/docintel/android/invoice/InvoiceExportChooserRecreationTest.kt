package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewJson
import vn.edu.docintel.android.review.ReviewNotice

class InvoiceExportChooserRecreationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)

    @Test fun recreationWhileActualChooserIsOpenRetainsOnlyOneExplicitOperation() {
        InvoiceExportHttpSession().use { http ->
            val expected = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose); app.open()
            val originalActivity = compose.activity
            val model = app.main { app.review() }
            val filename = "document-${expected.target.documentId}-r${expected.revision}.json"
            val before = http.stats(); val counts = http.stats("/__invoice219/stats")
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                val wait: (Long, () -> Boolean) -> Unit = { timeout, condition -> compose.waitUntil(timeout, condition) }
                app.export(); system.await(filename, wait)
                val id = app.main { model.exportRequest!!.id }
                // ActivityScenario.recreate() first forces RESUMED, which is impossible
                // while an actual external chooser owns the foreground. Request the
                // real framework recreation directly and observe its replacement.
                app.main { originalActivity.recreate() }
                compose.waitUntil(10000) { app.main {
                    listOf(Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED)
                        .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
                        .any { it is MainActivity && it !== originalActivity }
                } }
                system.await(filename, wait)
                app.main {
                    assertNotSame(originalActivity, compose.activity)
                    assertSame(model, app.review())
                    assertEquals(id, model.exportRequest?.id)
                    assertTrue(model.exportRequest?.launched == true)
                    assertFalse(model.state.accessVerified)
                }
                assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
                assertEquals(before.getInt("events"), http.stats().getInt("events"))
                system.save()
                compose.waitUntil(20000) { app.state().notice == ReviewNotice.EXPORTED && !app.state().busy }
                val uri = system.created(filename)
                val bytes = system.read(uri); val server = http.captured(expected)
                try { assertArrayEquals(server, bytes); ReviewJson.export(bytes, expected) }
                finally { bytes.fill(0); server.fill(0) }
                compose.activityRule.scenario.recreate()
                compose.waitUntil(15000) { app.state().accessVerified && !app.state().busy }
                app.main { assertNull(model.exportRequest); assertFalse(model.hasPendingExport) }
                assertEquals(counts.getInt("export_gets") + 1, http.stats("/__invoice219/stats").getInt("export_gets"))
                val after = http.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
                app.logout()
            }
        }
    }
}
