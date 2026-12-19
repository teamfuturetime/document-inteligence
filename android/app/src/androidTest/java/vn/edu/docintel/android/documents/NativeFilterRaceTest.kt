package vn.edu.docintel.android.documents

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Real app/TCP, explicitly held old response in a synthetic fault server. */
class NativeFilterRaceTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun changingFilterWhileTheOldResponseIsHeldKeepsOnlyTheNewQueryVisible() {
        val app = FilterUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            filterFixture("reset"); filterFixture("hold")
            app.choose("library-filter-status-queued")
            compose.waitUntil(5000) { filterFixture().getBoolean("held") }
            assertEquals(LibraryPhase.LOADING, app.state().phase); assertNull(app.state().page)
            app.choose("library-filter-status-succeeded")
            app.ready { it.request.filters.status == LibraryStatus.SUCCEEDED }
            val fresh = app.state().page!!
            assertEquals(1, fresh.total); assertEquals("a".repeat(32), fresh.items.single().documentId)
            val trace = filterFixture().getJSONArray("reads")
            assertEquals(2, trace.length())
            assertEquals("queued", trace.getJSONObject(0).getJSONObject("query").getString("status"))
            assertEquals("succeeded", trace.getJSONObject(1).getJSONObject("query").getString("status"))
            filterFixture("release")
            compose.waitUntil(5000) { !filterFixture().getBoolean("held") }
            compose.waitForIdle()
            assertEquals(fresh, app.state().page); assertEquals(LibraryPhase.READY, app.state().phase)
            assertNull(app.state().issue)
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
