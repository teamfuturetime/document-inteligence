package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Android/SQLite refresh; shrinking is an explicitly reversible fixture-owner mutation. */
class NativeFilterRefreshTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun refreshRepairsAnEmptyLastPageOnceAndLaterPreservesTheChosenFilters() {
        val app = FilterUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            compose.onNodeWithText("Trang sau").performScrollTo().performClick()
            app.ready { it.request.offset == 10 }
            filterFixture("reset"); filterFixture("shrink")
            compose.onNodeWithText("Làm mới danh sách").performScrollTo().performClick()
            app.ready { it.request.offset == 0 && it.page?.total == 1 }
            val reads = filterFixture().getJSONArray("reads")
            assertEquals(2, reads.length())
            assertEquals("10", reads.getJSONObject(0).getJSONObject("query").getString("offset"))
            assertEquals("0", reads.getJSONObject(1).getJSONObject("query").getString("offset"))
            assertEquals("a".repeat(32), app.state().page!!.items.single().documentId)
            app.choose("library-filter-type-hoa_don")
            app.ready { it.request.filters.type == LibraryDocumentType.INVOICE }
            app.choose("library-filter-status-succeeded")
            app.ready { it.request.filters.status == LibraryStatus.SUCCEEDED }
            val desired = app.state().request
            filterFixture("reset")
            compose.onNodeWithText("Làm mới danh sách").performScrollTo().performClick()
            app.ready { it.request == desired }
            val refresh = filterFixture().getJSONArray("reads")
            assertEquals(1, refresh.length())
            assertEquals("hoa_don", refresh.getJSONObject(0).getJSONObject("query").getString("document_type"))
            assertEquals("succeeded", refresh.getJSONObject(0).getJSONObject("query").getString("status"))
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
