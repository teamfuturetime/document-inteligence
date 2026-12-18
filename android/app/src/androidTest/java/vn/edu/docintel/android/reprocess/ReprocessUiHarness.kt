package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.json.JSONObject
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.documents.LibraryPhase
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.documents.libraryProofBase
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Real application harness; clone/admission/completion controls are explicitly synthetic. */
internal class ReprocessUiHarness(val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    lateinit var seed: JSONObject
    val documentId get() = seed.getString("document_id")
    val oldRun get() = seed.getString("run_id")
    fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        compose.runOnUiThread { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
    fun session(): SessionViewModel = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    fun library(): LibraryViewModel = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    fun review(): ReviewViewModel = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    fun model(): ReprocessViewModel = ViewModelProvider(compose.activity)[ReprocessViewModel::class.java]
    fun state() = main { model().state }
    fun sessionState() = main { session().state }
    fun libraryState() = main { library().state }
    fun reviewState() = main { review().state }
    fun login() {
        reprocessFixture("cleanup"); seed = reprocessFixture("new")
        main { session().configure(ConnectionSettings(libraryProofBase, "http://localhost:5173")) }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { !sessionState().busy && sessionState().ownerId != null && libraryState().phase == LibraryPhase.READY }
        compose.onNodeWithTag("library-open-$documentId").performScrollTo().performClick()
        compose.waitUntil(20_000) { state().source?.documentId == documentId && reviewState().snapshot?.revision == 3L &&
            reviewState().accessVerified && !reviewState().busy }
    }
    fun prepare() {
        compose.waitUntil(20_000) { !reviewState().busy }
        compose.onNodeWithTag("reprocess-prepare").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(20_000) { state().phase == ReprocessPhase.CONFIRMING }
    }
    fun confirm() = compose.onNodeWithTag("reprocess-confirm").performClick()
    fun done() {
        compose.waitUntil(20_000) { state().phase == ReprocessPhase.SUCCEEDED }
        val run = state().result!!.runId
        compose.waitUntil(20_000) { reviewState().snapshot?.target?.runId == run && reviewState().accessVerified && !reviewState().busy }
    }
    fun cleanup() {
        reprocessFixture("release")
        compose.waitUntil(5000) { !reprocessFixture().getBoolean("held") }
        main { review().discard(); session().logout() }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy && sessionState().ownerId == null }
        reprocessFixture("cleanup")
    }
}
