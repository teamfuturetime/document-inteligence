package vn.edu.docintel.android.history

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
import vn.edu.docintel.android.documents.libraryProofStats

/** Actual app/read-only TCP flow while a local review draft remains unsent. */
class NativeHistoryUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun openRefreshCloseHistoryKeepsTheUnsentDraftAndDoesNotCreateAnyEventsOrWrites() {
        val app = HistoryUiHarness(compose); val before = libraryProofStats()
        app.login()
        try {
            app.confirmed()
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("25")
            compose.waitUntil(5000) { app.reviewState().dirty }
            app.open()
            compose.onNodeWithTag("history-latest-${"1".repeat(32)}").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("history-latest-${"e".repeat(32)}").assertDoesNotExist()
            compose.onNodeWithText("Thao tác khác").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("DO_NOT_RENDER_HISTORY_CHANGE", substring = true).assertDoesNotExist()
            compose.onNodeWithText("future_private_action").assertDoesNotExist()
            compose.onNodeWithTag("history-refresh").performScrollTo().performClick(); app.ready()
            compose.onNodeWithTag("history-close").performScrollTo().performClick()
            assertNull(app.state().snapshot); assertFalse(app.state().open)
            assertTrue(app.reviewState().dirty); assertEquals(3L, app.reviewState().snapshot!!.revision)
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("25")))
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { app.logout() }
    }
}
