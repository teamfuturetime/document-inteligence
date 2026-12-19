package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Actual application UI/Android TCP/auth/SQLite with explicitly seeded data, no OCR. */
class NativeFilterUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    private val app get() = FilterUiHarness(compose)
    @Test fun pageTwoToGlobalSuccessThenCombinedEmptyAndClearUsesServerQueries() {
        val before = libraryProofStats(); val app = app
        app.login()
        try {
            compose.onNodeWithText("Trang sau").performScrollTo().performClick()
            app.ready { it.request.offset == 10 }
            app.choose("library-filter-status-succeeded")
            app.ready { it.request.filters.status == LibraryStatus.SUCCEEDED }
            assertEquals(0, app.state().request.offset)
            assertEquals("a".repeat(32), app.state().page!!.items.single().documentId)
            app.choose("library-filter-type-don_de_nghi")
            app.ready { it.request.filters.type == LibraryDocumentType.APPLICATION }
            assertEquals(0, app.state().page!!.total)
            compose.onNodeWithText("Không có tài liệu khớp với bộ lọc đang chọn.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("library-filter-clear").performScrollTo().performClick()
            app.ready { !it.request.filters.active }
            assertEquals(11, app.state().page!!.total); assertEquals(0, app.state().request.offset)
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
