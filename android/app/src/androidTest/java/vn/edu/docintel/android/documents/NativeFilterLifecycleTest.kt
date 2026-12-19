package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Process-local lifecycle retention and real owner switch; no saved filter preferences. */
class NativeFilterLifecycleTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun sameOwnerRecreationRetainsQueryButNewOwnerAndLogoutClearIt() {
        val app = FilterUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.choose("library-filter-type-hoa_don")
            app.ready { it.request.filters.type == LibraryDocumentType.INVOICE }
            app.choose("library-filter-status-succeeded")
            app.ready { it.request.filters.status == LibraryStatus.SUCCEEDED }
            val desired = app.state().request; val alpha = app.sessionState().ownerId
            compose.activityRule.scenario.recreate()
            app.ready { it.request == desired && app.sessionState().verified }
            assertEquals(alpha, app.sessionState().ownerId)
            compose.onNodeWithTag("library-filter-status-succeeded").assertIsSelected()
            assertEquals("a".repeat(32), app.state().page!!.items.single().documentId)
            app.main { app.session().login("beta", "synthetic-passphrase-96".toCharArray()) }
            compose.waitUntil(20_000) { app.sessionState().verified && !app.sessionState().busy &&
                app.sessionState().ownerId != null && app.sessionState().ownerId != alpha && app.state().phase == LibraryPhase.READY }
            assertEquals(DocumentFilters(), app.state().request.filters)
            assertEquals(0, app.state().request.offset); assertEquals(1, app.state().page!!.total)
            assertEquals("b".repeat(32), app.state().page!!.items.single().documentId)
            assertNull(app.state().selected)
            compose.onNodeWithText("confirmed-library.png").assertDoesNotExist()
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
        assertEquals(DocumentFilters(), app.state().request.filters)
        assertNull(app.state().page); assertNull(app.state().selected)
    }
}
