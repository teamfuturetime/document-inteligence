package vn.edu.docintel.android.documents

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Real app, authenticated HTTP and persisted fixture. Navigation must leave server counts unchanged. */
class NativeDraftExitTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    private val app = FilterUiHarness(compose)
    private val title get() = compose.onNodeWithText("Có chỉnh sửa chưa lưu")
    private val leave get() = compose.onNodeWithText("Bỏ chỉnh sửa và tiếp tục")
    private val selected = "a".repeat(32)

    private fun back() {
        app.main { compose.activity.onBackPressedDispatcher.onBackPressed() }
        title.assertIsDisplayed()
    }

    private fun withDraft(check: () -> Unit) {
        val before = libraryProofStats().toString()
        app.login()
        try {
            compose.onNodeWithText("Trang sau").performScrollTo().performClick()
            app.ready { it.request.offset == 10 }
            compose.onNodeWithTag("library-open-$selected").performScrollTo().performClick()
            compose.waitUntil(20_000) { app.reviewState().snapshot?.revision == 3L && app.reviewState().canEdit }
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("25")
            compose.waitUntil(5000) { app.reviewState().dirty }
            check()
            assertEquals(before, libraryProofStats().toString())
        } finally {
            if (compose.activityRule.scenario.state != androidx.lifecycle.Lifecycle.State.DESTROYED &&
                app.sessionState().ownerId != null) app.logout()
        }
    }

    @Test fun firstEditAndBackInOneMainTurnCannotExitSilently() = withDraft {
        app.main { app.review().discard() }
        compose.waitForIdle()
        assertFalse(app.reviewState().dirty)
        app.main {
            app.review().edit("total_amount", "42")
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        title.assertIsDisplayed()
        compose.onNodeWithText("Tiếp tục sửa").performClick()
        assertTrue(app.reviewState().dirty)
        assertEquals(3L, app.reviewState().snapshot!!.revision)
    }

    @Test fun backDismissThenDiscardDelegatesOnce() = withDraft {
        back()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        title.assertDoesNotExist()
        assertTrue(app.reviewState().dirty)
        assertEquals(3L, app.reviewState().snapshot!!.revision)
        back()
        // Observe the delegated Back without terminating the test Activity.
        var calls = 0
        val observer = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { calls++ }
        }
        app.main { compose.activity.onBackPressedDispatcher.addCallback(observer) }
        try {
            leave.performClick()
            compose.runOnIdle { assertEquals(1, calls) }
            assertFalse(app.reviewState().dirty)
            assertEquals(3L, app.reviewState().snapshot!!.revision)
        } finally { app.main { observer.remove() } }
    }

    @Test fun switchAfterExplicitDiscardOpensOnlyTheChosenDocument() = withDraft {
        app.choose("library-filter-status-queued")
        app.ready { it.request.filters.status == LibraryStatus.QUEUED }
        val target = app.state().page!!.items.first().documentId
        compose.onNodeWithTag("library-open-$target").performScrollTo().performClick()
        title.assertIsDisplayed()
        assertEquals(selected, app.state().selected!!.documentId)
        leave.performClick()
        compose.waitUntil(20_000) { app.state().selected?.documentId == target && app.reviewState().snapshot == null }
        assertFalse(app.reviewState().dirty)
        title.assertDoesNotExist()
    }

    @Test fun rotationCancelsPendingBackButKeepsDraft() = withDraft {
        val portrait = compose.activity
        val original = portrait.requestedOrientation
        val draft = app.reviewState().draft
        try {
            back()
            app.main { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            compose.waitUntil(20_000) {
                app.main {
                    compose.activity !== portrait &&
                        compose.activity.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED &&
                        compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                } && app.sessionState().verified && app.state().phase == LibraryPhase.READY &&
                    app.reviewState().canEdit
            }
            compose.onNodeWithTag("review-edit-total_amount").performScrollTo().assertIsDisplayed()
            title.assertDoesNotExist()
            assertEquals(draft, app.reviewState().draft)
            assertEquals(selected, app.state().selected!!.documentId)
            assertEquals(3L, app.reviewState().snapshot!!.revision)
            back()
            compose.activityRule.scenario.recreate()
            compose.waitUntil(20_000) { app.sessionState().verified && app.reviewState().canEdit }
            title.assertDoesNotExist()
            assertEquals(draft, app.reviewState().draft)
        } finally { app.main { compose.activity.requestedOrientation = original } }
    }

    @Test fun ownerSwitchRevokesPendingBackAndDraft() = withDraft {
        val owner = app.sessionState().ownerId
        back()
        app.main { app.session().login("beta", "synthetic-passphrase-96".toCharArray()) }
        app.ready { app.sessionState().ownerId != owner && it.page?.total == 1 }
        title.assertDoesNotExist()
        assertNull(app.state().selected)
        assertNull(app.reviewState().snapshot)
        assertFalse(app.reviewState().dirty)
    }

    @Test fun backendRemovalImmediatelyUnbindsPendingDraft() = withDraft {
        back()
        app.main { app.session().configure(vn.edu.docintel.android.session.ConnectionSettings("", "")) }
        compose.waitUntil(5000) { app.reviewState().snapshot == null && app.state().selected == null }
        title.assertDoesNotExist()
        assertFalse(app.sessionState().configured)
        assertFalse(app.reviewState().dirty)
    }

    @Test fun logoutClearsDialogWithoutWaitingForConfirmation() = withDraft {
        back()
        app.main { app.session().logout() }
        compose.waitUntil(20_000) { app.sessionState().verified && app.reviewState().snapshot == null }
        title.assertDoesNotExist()
        assertNull(app.sessionState().ownerId)
        assertFalse(app.reviewState().dirty)
    }
}
