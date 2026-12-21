package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewJson
import vn.edu.docintel.android.review.ReviewNotice

/** Actual ACTION_CREATE_DOCUMENT cancel/save through DocumentsUI and a real DocumentsProvider. */
class InvoiceExportDocumentsTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded: RuleChain = RuleChain.outerRule(Timeout.seconds(180)).around(compose)

    @Test fun cancelThenSaveWritesExactlyTheConfirmedServerResponseAndLogoutKeepsTheCopy() {
        compose.invoiceEditorProfile()
        InvoiceExportHttpSession().use { http ->
            val expected = runBlocking { http.prepareConfirmed() }
            val app = InvoiceExportApp(compose)
            app.open()
            val filename = "document-${expected.target.documentId}-r${expected.revision}.json"
            val before = http.stats()
            val counts = http.stats("/__invoice219/stats")
            compose.onNodeWithTag("review-export").performScrollTo().assertIsDisplayed()
            app.capture("ready")
            InvoiceExportDocumentsUi(compose.activity.contentResolver).use { system ->
                val wait: (Long, () -> Boolean) -> Unit = { timeout, condition -> compose.waitUntil(timeout, condition) }
                app.export(); system.await(filename, wait); system.cancel(); app.ready()
                assertNull(app.state().exported)
                assertEquals(expected.target, app.state().snapshot?.target)
                assertEquals(expected.revision, app.state().snapshot?.revision)
                assertEquals(counts.getInt("export_gets"), http.stats("/__invoice219/stats").getInt("export_gets"))
                assertEquals(before.getInt("events"), http.stats().getInt("events"))
                app.export(); system.await(filename, wait); system.save()
                compose.waitUntil(20000) { app.state().notice == ReviewNotice.EXPORTED && !app.state().busy }
                val uri = system.created(filename)
                val bytes = system.read(uri)
                val server = http.captured(expected)
                try {
                    assertArrayEquals("DocumentsUI must preserve every response byte", server, bytes)
                    ReviewJson.export(bytes, expected)
                    assertEquals(expected.revision, app.state().exported?.revision)
                    assertEquals(bytes.size, app.state().exported?.sizeBytes)
                    compose.onNodeWithText("SHA256:", substring = true).performScrollTo().assertIsDisplayed()
                        .assertTextContains(app.state().exported!!.sha256, substring = true)
                    app.capture("saved")
                    val after = http.stats()
                    for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                    assertEquals(before.getInt("events") + 1, after.getInt("events"))
                    assertEquals(counts.getInt("export_gets") + 1, http.stats("/__invoice219/stats").getInt("export_gets"))
                    app.export(); system.await(filename, wait); system.cancel(); app.ready()
                    assertNull("Canceling a new attempt must not retain the previous success receipt", app.state().exported)
                    assertNotEquals(ReviewNotice.EXPORTED, app.state().notice)
                    assertEquals(after.getInt("events"), http.stats().getInt("events"))
                    assertEquals(counts.getInt("export_gets") + 1, http.stats("/__invoice219/stats").getInt("export_gets"))
                    app.logout()
                    assertArrayEquals(bytes, system.read(uri))
                } finally { bytes.fill(0); server.fill(0) }
            }
        }
    }
}
