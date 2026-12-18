package vn.edu.docintel.android.documents

import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionIssue
import vn.edu.docintel.android.session.SessionViewModel

/** Actual debug app reproduction of R194-01, including a retained persisted document. */
class LibraryEmptyBackendTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        compose.runOnUiThread { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
    private fun session() = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    private fun library() = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    private fun review() = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    private fun clearBackendInUi() {
        compose.onNodeWithText("Địa chỉ backend").performScrollTo().performTextClearance()
        compose.onNodeWithText("Kiểm tra kết nối").performScrollTo().performClick()
        compose.waitUntil(10_000) { main { session().state.issue == SessionIssue.CONFIGURATION } }
        compose.onNodeWithText("Địa chỉ không hợp lệ.", substring = true).assertExists()
        assertNull(main { library().state.selected }); assertNull(main { library().state.page })
        compose.onNodeWithTag("review-edit-total_amount").assertDoesNotExist()
    }
    @Test fun clearingTheDebugBackendKeepsTheConfigurationScreenAlive() {
        clearBackendInUi()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Kiểm tra kết nối").performScrollTo().assertIsEnabled()
        assertEquals("", main { session().settings.baseUrl })
    }
    @Test fun clearingBackendWithAConfirmedDocumentRetainedDropsTheOldReviewWithoutACrash() {
        val before = libraryProofStats()
        main { session().configure(ConnectionSettings(libraryProofBase, "http://localhost:5173")) }
        compose.waitUntil(20_000) { main { session().state.verified && !session().state.busy } }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { main { library().state.phase == LibraryPhase.READY } }
        compose.onNodeWithText("Trang sau").performScrollTo().performClick()
        compose.waitUntil(20_000) { main { library().state.phase == LibraryPhase.READY && library().state.request.offset == 10 } }
        compose.onNodeWithTag("library-open-${"a".repeat(32)}").performScrollTo().performClick()
        compose.waitUntil(20_000) { main { review().state.snapshot?.revision == 3L && !review().state.busy } }
        clearBackendInUi()
        compose.waitUntil(10_000) { main { review().state.snapshot == null } }
        assertEquals(before.toString(), libraryProofStats().toString())
    }
}

/** Release-default configuration rendered in a debug test host, not execution of a release APK. */
class LibraryReleaseDefaultsTest {
    @get:Rule val compose = createComposeRule()
    @Test fun unconfiguredReleaseDefaultsComposeWithoutCreatingAGatewayOrOwnerBinding() {
        val session = SessionViewModel(createGateway = { fail("Unconfigured release attempted network"); throw AssertionError() }, debug = false)
        val model = LibraryViewModel()
        compose.setContent {
            val state = rememberLibraryState(session, model)
            val owner = LibraryOwner(session.ownerRevision, session.settings.baseUrl)
            check(retainedLibraryDocument(model, owner) == null)
            Text("${state.phase}:${session.state.configured}")
        }
        compose.onNodeWithText("EMPTY:false").assertExists()
        assertEquals(ConnectionSettings.defaults(false), session.settings)
        assertNull(model.state.page); assertNull(model.state.selected)
    }
}
