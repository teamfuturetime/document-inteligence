package vn.edu.docintel.android.invoice

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.*

/** Controlled result timing, real Activity/session/TCP/SQLite and ContentResolver. Not DocumentsUI. */
class InvoiceExportStartedResultTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(120)).around(compose)
    @Test fun resultBeforeResumeWaitsForVerifiedReadAndDuplicateDeliveryHasNoSideEffects() {
        InvoiceExportHttpSession().use { http ->
            val expected = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose); app.open()
            val writes = AtomicInteger(); var refreshes = 0
            val uri = Uri.parse("content://vn.edu.docintel.android.test.export/success")
            val resolver = compose.activity.contentResolver
            val destination = object : ExportDestination {
                override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                    verify(); writes.incrementAndGet(); AndroidExportDestination(resolver, uri).write(bytes, verify)
                }
            }
            val id = app.main { assertNotNull(app.review().prepareExport()); app.review().exportRequest!!.id }
            val before = http.stats(); val counts = http.stats("/__invoice219/stats")
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            app.main { app.review().acceptExportResult(id, destination) { refreshes++; app.session().refresh() } }
            compose.waitUntil(15000) { app.main { app.session().state.verified && !app.session().state.busy && !app.review().state.busy } }
            app.main { assertFalse(app.review().state.accessVerified); assertNull(app.review().state.exported); assertTrue(app.review().hasPendingExport) }
            assertEquals(0, writes.get())
            assertEquals(before.getInt("events"), http.stats().getInt("events"))
            assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(20000) { app.state().exported != null && !app.state().busy }
            val bytes = resolver.openInputStream(uri)!!.use { it.readBytes() }; val server = http.captured(expected)
            try { assertArrayEquals(server, bytes); ReviewJson.export(bytes, expected) }
            finally { bytes.fill(0); server.fill(0) }
            val readbacks = http.stats("/__invoice219/stats")
            app.main {
                repeat(2) { app.review().acceptExportResult(id, destination) { refreshes++; app.session().refresh() } }
                assertTrue(app.review().state.accessVerified)
            }
            compose.waitForIdle()
            assertEquals(1, refreshes); assertEquals(1, writes.get())
            assertEquals(readbacks.getInt("detail_gets"), http.stats("/__invoice219/stats").getInt("detail_gets"))
            assertEquals(counts.getInt("export_gets") + 1, readbacks.getInt("export_gets"))
            val after = http.stats()
            for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertEquals(before.getInt("events") + 1, after.getInt("events"))
            app.logout()
        }
    }
}
