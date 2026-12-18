package vn.edu.docintel.android.documents

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionUiState
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.UploadViewModel

/** Actual app/Compose/Android TCP against seeded persisted reviews; no native OCR claim. */
class NativeLibraryUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        compose.runOnUiThread { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
    private fun session(): SessionViewModel = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    private fun library(): LibraryViewModel = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    private fun review(): ReviewViewModel = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    private fun sessionState(): SessionUiState = main { session().state }
    private fun libraryState(): LibraryUiState = main { library().state }
    private fun reviewState(): ReviewUiState = main { review().state }
    private fun login() {
        main { session().configure(ConnectionSettings(libraryProofBase, "http://localhost:5173")) }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { sessionState().ownerId != null && libraryState().phase == LibraryPhase.READY }
    }

    @Test fun browseTwoPagesReopenConfirmedAndKeepAnUnsentDraftAcrossRecreation() {
        val before = libraryProofStats()
        login()
        assertEquals(10, libraryState().page!!.items.size)
        compose.onNodeWithText("Trang sau").performScrollTo().performClick()
        compose.waitUntil(20_000) { libraryState().phase == LibraryPhase.READY && libraryState().request.offset == 10 }
        val openTag = "library-open-${"a".repeat(32)}"
        compose.onNodeWithTag(openTag).performScrollTo().performClick()
        compose.waitUntil(20_000) { reviewState().snapshot?.revision == 3L && !reviewState().busy }
        assertTrue(reviewState().snapshot!!.confirmed)
        assertEquals(UploadPhase.EMPTY, main { ViewModelProvider(compose.activity)[UploadViewModel::class.java].state.phase })
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("0")))
            .performTextReplacement("25")
        compose.waitUntil(5000) { reviewState().dirty }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) { sessionState().verified && reviewState().snapshot != null && !reviewState().busy }
        assertTrue(reviewState().dirty); assertEquals(3L, reviewState().snapshot!!.revision)
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("25")))
        compose.onNodeWithTag(openTag).performScrollTo().assertIsNotEnabled()
        assertEquals(before.toString(), libraryProofStats().toString())
        main { review().discard(); session().logout() }
        compose.waitUntil(20_000) { sessionState().verified && sessionState().ownerId == null }
    }
    @Test fun switchingOwnerHidesThePreviousReviewAndQueuedDocumentsRemainReadOnly() {
        val before = libraryProofStats()
        login()
        compose.onNodeWithText("Trang sau").performScrollTo().performClick()
        compose.waitUntil(20_000) { libraryState().phase == LibraryPhase.READY && libraryState().request.offset == 10 }
        compose.onNodeWithTag("library-open-${"a".repeat(32)}").performScrollTo().performClick()
        compose.waitUntil(20_000) { reviewState().snapshot?.confirmed == true && !reviewState().busy }
        val alpha = sessionState().ownerId
        main { session().login("beta", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { sessionState().verified && sessionState().ownerId != null &&
            sessionState().ownerId != alpha && libraryState().phase == LibraryPhase.READY && reviewState().snapshot == null }
        assertEquals(1, libraryState().page!!.total); assertNull(libraryState().selected)
        compose.onNodeWithText("confirmed-library.png").assertDoesNotExist()
        compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
        compose.onNodeWithTag("library-open-${"b".repeat(32)}").performScrollTo().performClick()
        compose.waitUntil(20_000) { libraryState().selected?.documentId == "b".repeat(32) && !libraryState().opening }
        compose.onNodeWithText("OCR chưa hoàn tất. Bạn có thể tải lại trạng thái; chưa thể sửa hoặc xác nhận.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("review-confirm").assertDoesNotExist()
        assertNull(reviewState().snapshot)
        assertEquals(before.toString(), libraryProofStats().toString())
        main { session().logout() }
        compose.waitUntil(20_000) { sessionState().verified && sessionState().ownerId == null }
    }
}
