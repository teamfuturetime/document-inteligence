package vn.edu.docintel.android.source

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.SourceImageViewer
import vn.edu.docintel.android.ui.SourceViewportModel

class SourceViewportRecreationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun sameContextRetainsZoomAcrossActivityRecreation() {
        val image = BitmapSourceImage(
            Bitmap.createBitmap(80, 140, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) },
            SourceFrame(80, 140),
        )
        val scenario = compose.activityRule.scenario
        fun show() = scenario.onActivity { activity ->
            val model = ViewModelProvider(activity)[SourceViewportModel::class.java]
            activity.setContent {
                SideEffect { model.bind("synthetic-context") }
                DocumentIntelligenceTheme {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                        SourceImageViewer(SourceUiState(SourcePhase.READY, image = image), model.current("synthetic-context"),
                            { model.update("synthetic-context", it) }, {})
                    }
                }
            }
        }
        show()
        compose.onNodeWithText("Phóng to").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        scenario.onActivity { assertEquals(1.5f, ViewModelProvider(it)[SourceViewportModel::class.java].current("synthetic-context").zoom, .01f) }
        compose.onNodeWithText("Thu phóng 150%", substring = true).assertIsDisplayed()
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(8_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        scenario.recreate()
        show()
        scenario.onActivity { assertEquals(1.5f, ViewModelProvider(it)[SourceViewportModel::class.java].current("synthetic-context").zoom, .01f) }
        compose.onNodeWithText("Thu phóng 150%", substring = true).assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = instrumentation.uiAutomation.takeScreenshot()
        assertNotNull(screenshot)
        try {
            instrumentation.targetContext.cacheDir.resolve("issue188-portrait.png").outputStream().use {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { screenshot.recycle() }
        val fit = compose.onNodeWithText("Vừa khung")
        fit.performSemanticsAction(SemanticsActions.OnClick)
        fit.assertIsNotEnabled()
    }
}
