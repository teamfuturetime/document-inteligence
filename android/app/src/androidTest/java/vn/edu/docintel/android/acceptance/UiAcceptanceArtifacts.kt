package vn.edu.docintel.android.acceptance

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.util.Xml
import android.view.Choreographer
import android.view.PixelCopy
import android.view.ViewTreeObserver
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
                if (Build.VERSION.SDK_INT >= 29) {
                    view.viewTreeObserver.registerFrameCommitCallback { frame.countDown() }
                } else {
                    // API24 has no frame-commit callback or Window PixelCopy overload.
                    // Observe an actual draw, then the next frame; do not replace the
                    // synchronization barrier with a sleep or a retried assertion.
                    val observer = view.viewTreeObserver
                    val listener = object : ViewTreeObserver.OnDrawListener {
                        private var observed = false
                        override fun onDraw() {
                            if (observed) return
                            observed = true
                            view.post {
                                if (observer.isAlive) observer.removeOnDrawListener(this)
                                Choreographer.getInstance().postFrameCallback { frame.countDown() }
                            }
                        }
                    }
                    observer.addOnDrawListener(listener)
                }
                view.postInvalidateOnAnimation()
            }
            assertTrue("App rendered frame was not committed", frame.await(5, TimeUnit.SECONDS))
            if (Build.VERSION.SDK_INT < 29) {
                instrumentation.waitForIdleSync()
                automation.waitForIdle(100, 5_000)
                checkNotNull(automation.takeScreenshot())
            } else {
            val copied = CountDownLatch(1)
            var result = -1
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window, bitmap, { value -> result = value; copied.countDown() }, Handler(Looper.getMainLooper()))
            assertTrue("App frame PixelCopy did not complete", copied.await(5, TimeUnit.SECONDS))
            assertEquals(PixelCopy.SUCCESS, result)
            bitmap
            }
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
            .put("android_api", Build.VERSION.SDK_INT)
            .put("capture_method", if (root.packageName?.toString() == app.packageName && Build.VERSION.SDK_INT >= 29) "frame_commit_window_pixelcopy" else "draw_frame_barrier_system_screenshot")
            .put("captured_at_ms", System.currentTimeMillis())
            .put("font_scale", activity.resources.configuration.fontScale.toDouble())
            .put("orientation", activity.resources.configuration.orientation)
        File(directory, "$label.json").writeText(details.toString(2), Charsets.UTF_8)
    }
}
