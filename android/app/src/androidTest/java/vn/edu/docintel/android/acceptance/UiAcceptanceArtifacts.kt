package vn.edu.docintel.android.acceptance

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Xml
import android.view.PixelCopy
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.*

/** Test-only renderer/system-window capture, never packaged in the production APK. */
internal object UiAcceptanceArtifacts {
    fun capture(activity: Activity, label: String, details: JSONObject = JSONObject()) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val app = instrumentation.targetContext.applicationContext
        instrumentation.waitForIdleSync()
        automation.waitForIdle(100, 5_000)
        val directory = File(app.cacheDir, "issue122").apply { mkdirs() }
        val root = checkNotNull(automation.rootInActiveWindow)
        val screenshot = if (root.packageName?.toString() == app.packageName) {
            val frame = CountDownLatch(1)
            instrumentation.runOnMainSync {
                val view = activity.window.decorView
                view.viewTreeObserver.registerFrameCommitCallback { frame.countDown() }
                view.postInvalidateOnAnimation()
            }
            assertTrue("App rendered frame was not committed", frame.await(5, TimeUnit.SECONDS))
            val copied = CountDownLatch(1)
            var result = -1
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window, bitmap, { value -> result = value; copied.countDown() }, Handler(Looper.getMainLooper()))
            assertTrue("App frame PixelCopy did not complete", copied.await(5, TimeUnit.SECONDS))
            assertEquals(PixelCopy.SUCCESS, result)
            bitmap
        } else checkNotNull(automation.takeScreenshot())
        try { File(directory, "$label.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { screenshot.recycle() }
        File(directory, "$label.xml").writer(Charsets.UTF_8).use { writer ->
            val xml = Xml.newSerializer(); xml.setOutput(writer); xml.startDocument("UTF-8", true)
            fun node(n: AccessibilityNodeInfo) {
                val bounds = Rect(); n.getBoundsInScreen(bounds)
                xml.startTag(null, "node")
                for ((key, value) in mapOf("package" to n.packageName, "text" to n.text, "content-desc" to n.contentDescription,
                    "resource-id" to n.viewIdResourceName, "bounds" to bounds.toShortString())) xml.attribute(null, key, value?.toString().orEmpty())
                for (i in 0 until n.childCount) n.getChild(i)?.let(::node)
                xml.endTag(null, "node")
            }
            node(root); xml.endDocument()
        }
        details.put("stage", label).put("system_package", root.packageName)
            .put("captured_at_ms", System.currentTimeMillis())
            .put("font_scale", activity.resources.configuration.fontScale.toDouble())
            .put("orientation", activity.resources.configuration.orientation)
        File(directory, "$label.json").writeText(details.toString(2), Charsets.UTF_8)
    }
}
