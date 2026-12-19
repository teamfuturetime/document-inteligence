package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Real Android transport; 503 is an explicit test-server fault, not a claimed physical outage. */
class NativeFilterRetryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun transientFilteredReadKeepsOwnerAndQueryUntilTheUserRetriesOnce() {
        val app = FilterUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.choose("library-filter-type-hoa_don")
            app.ready { it.request.filters.type == LibraryDocumentType.INVOICE }
            val owner = app.sessionState().ownerId
            val desired = app.state().request
            filterFixture("reset"); filterFixture("fail")
            compose.onNodeWithText("Làm mới danh sách").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.state().phase == LibraryPhase.ERROR }
            assertEquals(LibraryIssue.CONNECTION_OR_CONTRACT, app.state().issue)
            assertEquals(desired, app.state().request); assertNull(app.state().page)
            assertEquals(owner, app.sessionState().ownerId)
            compose.onNodeWithTag("library-filter-type-hoa_don").assertIsSelected()
            compose.waitForIdle()
            val failedReads = filterFixture().getJSONArray("reads")
            assertEquals(1, failedReads.length())
            assertEquals("controlled_503", failedReads.getJSONObject(0).getString("result"))
            compose.onNodeWithText("Làm mới danh sách").performScrollTo().performClick()
            app.ready { it.request == desired }
            assertEquals(6, app.state().page!!.total)
            val allReads = filterFixture().getJSONArray("reads")
            assertEquals(2, allReads.length())
            assertEquals(allReads.getJSONObject(0).getJSONObject("query").toString(),
                allReads.getJSONObject(1).getJSONObject("query").toString())
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
