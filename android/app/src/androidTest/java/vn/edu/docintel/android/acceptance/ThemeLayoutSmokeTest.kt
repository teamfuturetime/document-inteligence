package vn.edu.docintel.android.acceptance

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Host supplies and independently records actual font/orientation before launch. */
class ThemeLayoutSmokeTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(120)).around(compose)

    @Test fun themeAndSessionControlsRemainReachable() {
        DedicatedEmulatorGate.requireExpectedApi()
        val args = InstrumentationRegistry.getArguments()
        val landscape = args.getString("orientation") == "landscape"
        compose.runOnUiThread { compose.activity.requestedOrientation = if (landscape)
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation ==
            if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT }
        val dark = args.getString("theme_mode") == "dark"
        val label = if (dark) "Tối" else "Sáng"
        val stage = checkNotNull(args.getString("capture_label"))
        require(stage.matches(Regex("[a-zA-Z0-9_-]+")))
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("theme-selector").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("theme-selector").performScrollTo().performClick()
        compose.onNodeWithText(label).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Giao diện: $label").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("theme-selector").assertIsEnabled().performScrollTo().assertIsDisplayed()
        UiAcceptanceArtifacts.capture(compose.activity, "$stage-root", JSONObject().put("classification", "actual app root; no backend"))
        compose.onNodeWithTag("theme-selector").performClick()
        for (option in listOf("Sáng", "Tối", "Theo hệ thống")) compose.onNodeWithText(option).assertIsDisplayed()
        compose.onNodeWithText(label).assertIsSelected()
        UiAcceptanceArtifacts.capture(compose.activity, "$stage-dialog")
        // PixelCopy(activity.window) excludes a Dialog's separate window on API26+.
        // Keep that activity image and additionally capture the actual dialog window.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(100, 5_000)
        val screenshot = checkNotNull(automation.takeScreenshot())
        try {
            File(compose.activity.cacheDir, "issue122/$stage-dialog-system.png").outputStream().use {
                check(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { screenshot.recycle() }
        compose.onNodeWithText("Đóng").performClick()
        compose.onNodeWithText("Địa chỉ backend").performScrollTo().assertIsDisplayed()
        UiAcceptanceArtifacts.capture(compose.activity, "$stage-connection")
    }
}
