package vn.edu.docintel.android.documents

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Real app keeps an unsent local draft while a separate GET query changes. */
class NativeFilterDraftTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun filteringKeepsSelectedConfirmedRevisionAndDoesNotSaveOrDiscardItsDirtyDraft() {
        val app = FilterUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            compose.onNodeWithText("Trang sau").performScrollTo().performClick()
            app.ready { it.request.offset == 10 }
            compose.onNodeWithTag("library-open-${"a".repeat(32)}").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.reviewState().snapshot?.revision == 3L && !app.reviewState().busy }
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("25")
            compose.waitUntil(5000) { app.reviewState().dirty }
            app.choose("library-filter-status-queued")
            app.ready { it.request.filters.status == LibraryStatus.QUEUED }
            assertEquals(0, app.state().request.offset); assertEquals(3, app.state().page!!.total)
            assertEquals("a".repeat(32), app.state().selected!!.documentId)
            assertEquals(3L, app.reviewState().snapshot!!.revision); assertTrue(app.reviewState().dirty)
            val another = app.state().page!!.items.first().documentId
            compose.onNodeWithTag("library-open-$another").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithText("Có chỉnh sửa chưa lưu").assertIsDisplayed()
            compose.onNodeWithText("Tiếp tục sửa").performClick()
            assertEquals("a".repeat(32), app.state().selected!!.documentId)
            assertEquals(3L, app.reviewState().snapshot!!.revision)
            assertTrue(app.reviewState().dirty)
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("25")))
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
