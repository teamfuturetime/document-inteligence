package vn.edu.docintel.android.history

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.LibraryPhase
import vn.edu.docintel.android.documents.libraryProofBase
import vn.edu.docintel.android.documents.libraryProofStats

internal fun historyFault(operation: String? = null): JSONObject {
    val connection = URL("$libraryProofBase/__history/${operation ?: "state"}").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000; connection.readTimeout = 5000
        if (operation != null) { connection.requestMethod = "POST"; connection.doOutput = true }
        assertEquals(200, connection.responseCode)
        return connection.inputStream.use { JSONObject(String(it.readBytes(), Charsets.UTF_8)) }
    } finally { connection.disconnect() }
}

/** Actual app/TCP with an explicitly held synthetic response; no physical outage claim. */
class NativeHistoryIsolationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun historyForANeverAppearsUnderBWhenTheOldResponseReturnsLate() {
        val app = HistoryUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.confirmed(); historyFault("reset"); historyFault("hold")
            compose.onNodeWithTag("history-open").performScrollTo().performClick()
            compose.waitUntil(5000) { historyFault().getBoolean("held") }
            assertNull(app.state().snapshot)
            compose.onNodeWithText("Trang trước").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.libraryState().phase == LibraryPhase.READY && app.libraryState().request.offset == 0 }
            val next = app.libraryState().page!!.items.first().documentId
            compose.onNodeWithTag("library-open-$next").performScrollTo().performClick()
            app.ready(next)
            assertEquals(1, app.state().snapshot!!.runs.size); assertTrue(app.state().snapshot!!.events.isEmpty())
            historyFault("release"); compose.waitUntil(5000) { !historyFault().getBoolean("held") }; compose.waitForIdle()
            assertEquals(next, app.state().snapshot!!.target.documentId)
            assertTrue(app.state().snapshot!!.events.isEmpty())
            compose.onNodeWithText("Thao tác khác").assertDoesNotExist()
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { historyFault("release"); historyFault("reset"); app.logout() }
    }
    @Test fun switchingOwnerWhileHistoryIsHeldClearsThePanelAndDiscardsTheOldResult() {
        val app = HistoryUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.confirmed(); app.open(); val alpha = app.sessionState().ownerId
            historyFault("reset"); historyFault("hold")
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick()
            compose.waitUntil(5000) { historyFault().getBoolean("held") }
            app.main { app.session().login("beta", "synthetic-passphrase-96".toCharArray()) }
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy && app.sessionState().ownerId != null &&
                app.sessionState().ownerId != alpha && app.libraryState().phase == LibraryPhase.READY }
            assertNull(app.state().target); assertNull(app.state().snapshot); assertFalse(app.state().open)
            historyFault("release"); compose.waitUntil(5000) { !historyFault().getBoolean("held") }; compose.waitForIdle()
            assertNull(app.state().snapshot); assertNull(app.reviewState().snapshot)
            compose.onNodeWithTag("history-panel").assertDoesNotExist()
            assertEquals(1, app.libraryState().page!!.total)
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { historyFault("release"); historyFault("reset"); app.logout() }
    }
}
