package vn.edu.docintel.android

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.security.NetworkSecurityPolicy
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppShellTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = compose.activity.getString(id)

    @Test fun launchShowsHeadingAndHonestDisconnectedState() {
        compose.onNodeWithText(text(R.string.app_name)).assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText(text(R.string.connection_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.connection_not_configured)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.image_pick)).performScrollTo().assertIsDisplayed()
    }

    @Test fun aboutDialogOpensAndCloses() {
        compose.onNodeWithText(text(R.string.about_action)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.about_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.version_format).format("0.1.0 (1)")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.close_action)).performClick()
        compose.onNodeWithText(text(R.string.about_title)).assertDoesNotExist()
    }

    @Test fun aboutDialogSurvivesActivityRecreation() {
        compose.onNodeWithText(text(R.string.about_action)).performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(text(R.string.about_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.close_action)).performClick()
        compose.onNodeWithText(text(R.string.about_title)).assertDoesNotExist()
    }

    @Suppress("DEPRECATION")
    @Test fun sessionClientHasNetworkPermissionWithoutBackupOrBroadCleartext() {
        val activity = compose.activity
        val permissions = activity.packageManager.getPackageInfo(activity.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.INTERNET in permissions)
        assertFalse(activity.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        assertTrue(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("10.0.2.2"))
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("192.168.1.2"))
    }
}
