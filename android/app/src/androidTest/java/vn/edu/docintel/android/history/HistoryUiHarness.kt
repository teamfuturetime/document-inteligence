package vn.edu.docintel.android.history

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.LibraryPhase
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.documents.libraryProofBase
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

internal class HistoryUiHarness(val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        compose.runOnUiThread { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
    fun session(): SessionViewModel = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    fun library(): LibraryViewModel = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    fun history(): HistoryViewModel = ViewModelProvider(compose.activity)[HistoryViewModel::class.java]
    fun review(): ReviewViewModel = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    fun state() = main { history().state }
    fun libraryState() = main { library().state }
    fun sessionState() = main { session().state }
    fun reviewState() = main { review().state }
    fun login() {
        main { session().configure(ConnectionSettings(libraryProofBase, "http://localhost:5173")) }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { !sessionState().busy && sessionState().ownerId != null && libraryState().phase == LibraryPhase.READY }
    }
    fun confirmed() {
        compose.onNodeWithText("Trang sau").performScrollTo().performClick()
        compose.waitUntil(20_000) { libraryState().phase == LibraryPhase.READY && libraryState().request.offset == 10 }
        compose.onNodeWithTag("library-open-${"a".repeat(32)}").performScrollTo().performClick()
        compose.waitUntil(20_000) { state().target?.documentId == "a".repeat(32) && reviewState().snapshot?.revision == 3L && !reviewState().busy }
    }
    fun ready(document: String = "a".repeat(32)) {
        compose.waitUntil(20_000) { state().phase == HistoryPhase.READY && state().snapshot?.target?.documentId == document }
    }
    fun open() { compose.onNodeWithTag("history-open").performScrollTo().performClick(); ready() }
    fun logout() {
        main { review().discard(); session().logout() }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy && sessionState().ownerId == null }
    }
}
