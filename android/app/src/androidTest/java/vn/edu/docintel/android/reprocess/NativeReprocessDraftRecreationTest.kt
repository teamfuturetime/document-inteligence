package vn.edu.docintel.android.reprocess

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

/** New-run review identity remains stable through Activity recreation; no extra write or OCR. */
class NativeReprocessDraftRecreationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun completedNewRunKeepsItsOwnUnsentDraftAcrossRecreationWithoutReturningToTheOldRun() {
        val app = ReprocessUiHarness(compose); app.login()
        try {
            app.prepare(); app.confirm(); app.done()
            val newRun = app.state().result!!.runId
            assertNotEquals(app.oldRun, newRun); assertEquals(1L, app.reviewState().snapshot!!.revision)
            val before = reprocessFixture()
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("25")
            compose.waitUntil(5000) { app.reviewState().dirty }
            compose.activityRule.scenario.recreate(); app.done()
            assertEquals(newRun, app.state().result!!.runId)
            assertEquals(newRun, app.reviewState().snapshot!!.target.runId)
            assertEquals(1L, app.reviewState().snapshot!!.revision); assertTrue(app.reviewState().dirty)
            assertFalse(app.reviewState().snapshot!!.confirmed); assertFalse(app.main { app.review().hasPendingExport })
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("25")))
            compose.onNodeWithTag("library-open-${app.documentId}").performScrollTo().assertIsNotEnabled()
            val after = reprocessFixture()
            for (key in listOf("posts", "runs", "revisions", "events")) assertEquals(before.getInt(key), after.getInt(key))
        } finally { app.cleanup() }
    }
}
