package vn.edu.docintel.android.acceptance

import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import org.junit.rules.TestName
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.ui.*

class ThemePreferenceNativeTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var originalNight = 1
    private val testName = TestName()
    private val owned = object : ExternalResource() {
        override fun before() {
            DedicatedEmulatorGate.requireExpectedApi(); originalNight = ThemeNativeSupport.nightMode()
            ThemeNativeSupport.clearOwnedTheme(context)
            if (testName.methodName == "invalidReadAndWriteFailuresFallbackWithoutTouchingUnrelatedData") {
                File(context.filesDir, "theme-preference/mode").apply { parentFile!!.mkdirs(); writeText("123") }
            }
        }
        override fun after() {
            ThemeNativeSupport.setNight(originalNight)
            ThemeNativeSupport.clearOwnedTheme(context)
        }
    }
    @get:Rule val bounded = RuleChain.outerRule(testName).around(Timeout.seconds(180)).around(owned).around(compose)

    private fun ready() { compose.waitUntil(15_000) { compose.onAllNodesWithTag("theme-selector").fetchSemanticsNodes().isNotEmpty() } }
    private fun choose(label: String) {
        ready(); compose.onNodeWithTag("theme-selector").performScrollTo().performClick()
        compose.onNodeWithText(label, useUnmergedTree = false).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Giao diện: $label").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("theme-selector").assertIsEnabled()
    }
    private fun actual(dark: Boolean) {
        val expected = if (dark) "Đang sử dụng giao diện tối" else "Đang sử dụng giao diện sáng"
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("theme-selector").fetchSemanticsNodes().singleOrNull()
                ?.config?.getOrNull(SemanticsProperties.StateDescription) == expected
        }
        compose.onNodeWithTag("theme-selector").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected))
    }

    @Test fun systemAndExplicitModesResolveAgainstActualOsNight() {
        ready(); compose.onNodeWithText("Giao diện: Theo hệ thống").assertExists()
        ThemeNativeSupport.setNight(1); actual(false)
        ThemeNativeSupport.setNight(2); actual(true)
        val activity = compose.activity
        choose("Sáng"); actual(false); assertSame("Choice must not restart Activity", activity, compose.activity)
        ThemeNativeSupport.setNight(1); actual(false)
        choose("Tối"); actual(true)
        ThemeNativeSupport.setNight(2); actual(true)
        choose("Theo hệ thống"); actual(true)
        ThemeNativeSupport.setNight(1); actual(false)
    }

    @Test fun recreationRetainsAllThreeModesAndRadioSelectionSemantics() {
        for (label in listOf("Sáng", "Tối", "Theo hệ thống")) {
            choose(label)
            compose.activityRule.scenario.recreate(); ready()
            compose.onNodeWithText("Giao diện: $label").assertExists()
            compose.onNodeWithTag("theme-selector").performScrollTo().performClick()
            for (option in listOf("Sáng", "Tối", "Theo hệ thống")) compose.onNodeWithText(option).assertExists()
            compose.onNodeWithText(label).assertIsSelected()
            compose.onNodeWithText("Đóng").performClick()
        }
    }

    @Test fun appOverrideKeepsSystemNavigationAppearanceAndReadableStatusIcons() {
        fun capture(label: String) {
            val image = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                File(context.cacheDir, "issue122/$label.png").outputStream().use {
                    check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { image.recycle() }
        }
        ThemeNativeSupport.setNight(2); choose("Sáng"); actual(false)
        compose.runOnUiThread {
            val bars = WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView)
            assertTrue(bars.isAppearanceLightStatusBars)
            if (Build.VERSION.SDK_INT >= 26) assertFalse("System navigation retains OS-dark appearance", bars.isAppearanceLightNavigationBars)
        }
        capture("theme187-light-os-dark-chrome")
        ThemeNativeSupport.setNight(1); choose("Tối"); actual(true)
        compose.runOnUiThread {
            val bars = WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView)
            assertFalse(bars.isAppearanceLightStatusBars)
            if (Build.VERSION.SDK_INT >= 26) assertTrue("System navigation retains OS-light appearance", bars.isAppearanceLightNavigationBars)
        }
        capture("theme187-dark-os-light-chrome")
    }

    @Test fun invalidReadAndWriteFailuresFallbackWithoutTouchingUnrelatedData() {
        ready()
        val unrelated = File(context.filesDir, "issue187-owned-sentinel").apply { writeText("KEEP") }
        try {
            val base = File(context.filesDir, "theme-preference/mode")
            compose.onNodeWithText("Giao diện: Theo hệ thống").assertExists()
            compose.onNodeWithTag("theme-storage-error").assertExists()
            ThemeNativeSupport.clearOwnedTheme(context)
            check(base.parentFile!!.delete())
            base.parentFile!!.writeText("issue187-owned-write-blocker")
            compose.onNodeWithTag("theme-selector").performScrollTo().performClick()
            compose.onNodeWithText("Tối").performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Chưa lưu được", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Giao diện: Theo hệ thống").assertExists()
            compose.onNodeWithTag("theme-storage-error").assertExists()
            UiAcceptanceArtifacts.capture(compose.activity, "theme187-real-write-failure", JSONObject().put("classification", "controlled app-private file failure; real native UI"))
        } finally {
            assertEquals("KEEP", unrelated.readText()); unrelated.delete()
        }
    }

    @Test fun fileRoundTripNewInstanceAndBoundedInvalidValueAreSafe() {
        ready()
        val root = File(context.cacheDir, "issue187-storage-control").apply { mkdirs() }
        try {
            val repo = ThemePreferenceRepository(FileThemePreferenceStorage(root))
            assertEquals(ThemePreference.SYSTEM, repo.load().preference)
            for (mode in ThemePreference.entries) {
                assertTrue(repo.save(mode))
                assertEquals(mode, ThemePreferenceRepository(FileThemePreferenceStorage(root)).load().preference)
            }
            File(root, "theme-preference/mode").writeText("x".repeat(1024))
            assertEquals(ThemePreferenceRead(ThemePreference.SYSTEM, ThemePreferenceIssue.INVALID_VALUE), repo.load())
            UiAcceptanceArtifacts.capture(compose.activity, "theme187-storage-roundtrip", JSONObject().put("classification", "native platform file IO; no backend"))
        } finally {
            android.util.AtomicFile(File(root, "theme-preference/mode")).delete()
            File(root, "theme-preference").delete(); root.delete()
        }
    }
}
