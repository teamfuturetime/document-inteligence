package vn.edu.docintel.android.invoice

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.rules.TestRule

/** Verify the Activity configuration, rather than inferring it from host settings. */
internal fun <R: TestRule, A: ComponentActivity> AndroidComposeTestRule<R,A>.invoiceEditorProfile() {
    val args=InstrumentationRegistry.getArguments()
    if(args.getString("editorLandscape")=="true") {
        runOnUiThread {activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE}
        waitUntil(10000) {activity.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE}
        runOnUiThread {assertEquals(Configuration.ORIENTATION_LANDSCAPE,activity.resources.configuration.orientation)}
    }
    args.getString("editorFontScale")?.toFloat()?.let { expected ->
        runOnUiThread {assertEquals(expected,activity.resources.configuration.fontScale,0.01f)}
    }
}
