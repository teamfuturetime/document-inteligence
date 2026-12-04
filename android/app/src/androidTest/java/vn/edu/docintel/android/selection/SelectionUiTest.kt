package vn.edu.docintel.android.selection

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.rules.RuleChain
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R

/** Controlled-provider UI tests. Real system picker interactions are recorded separately. */
class SelectionUiTest {
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val boundedUi: RuleChain = RuleChain.outerRule(Timeout.seconds(45)).around(compose)
    private fun text(id: Int) = compose.activity.getString(id)
    private fun select(kind: String) {
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[SelectionViewModel::class.java].select(
                Uri.parse("content://vn.edu.docintel.android.test.images/$kind"),
            )
        }
    }
    private fun ready() {
        compose.waitUntil(10000) { state() is SelectionState.Ready }
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).performScrollTo().assertIsDisplayed()
    }
    private fun state(): SelectionState<ImagePreview> {
        var result: SelectionState<ImagePreview> = SelectionState.Empty
        compose.runOnUiThread { result = ViewModelProvider(compose.activity)[SelectionViewModel::class.java].state }
        return result
    }
    @Test fun pngPreviewSurvivesRecreationAndCanBeCleared() {
        select("png"); ready()
        compose.activityRule.scenario.recreate(); ready()
        compose.onNodeWithText(text(R.string.image_clear)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.image_empty)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).assertDoesNotExist()
    }
    @Test fun jpegReplacesPngWithAccessibleNamedControls() {
        select("png"); ready(); select("jpeg"); ready()
        compose.onNodeWithText("image/jpeg", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.image_replace)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.image_title)).performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }
    @Test fun permissionFailureRemovesOldPreviewAndAllowsReselection() {
        select("png"); ready(); select("denied")
        compose.waitUntil(10000) { state() is SelectionState.Failed }
        compose.onNodeWithText(text(R.string.image_permission_lost)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).assertDoesNotExist()
        select("jpeg"); ready()
    }
    @Test fun previewSurvivesLandscapeRotation() {
        select("png"); ready()
        try {
            compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            // Do not scroll/query the old semantics root while rotation is replacing the Activity.
            compose.waitUntil(10000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            ready()
            compose.onNodeWithText(text(R.string.image_clear)).performScrollTo().assertIsDisplayed()
        } finally {
            compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
    }
    @Test fun activityRecreationRetainsAnInFlightContentRead() {
        val resolver = compose.activity.contentResolver
        val uri = Uri.parse("content://vn.edu.docintel.android.test.images/held")
        resolver.call(uri, "hold", null, null)
        try {
            select("held")
            compose.waitUntil(5000) { resolver.call(uri, "started", null, null)?.getBoolean("started") == true }
            compose.activityRule.scenario.recreate()
            resolver.call(uri, "release", null, null)
            ready()
        } finally { resolver.call(uri, "release", null, null) }
    }
}
