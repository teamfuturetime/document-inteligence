package vn.edu.docintel.android.acceptance

import android.app.Application
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.MotionEvent
import android.view.InputDevice
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*

/** Emulator-only media preparation, not a picker-result injection or app storage grant. */
internal object Api24PickerMedia {
    data class Seed(val uri: Uri, val filename: String)
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val tapRequests = mutableMapOf<String, File>()
    fun selectionTapCompleted(filename: String): Boolean = tapRequests[filename]?.let { !it.exists() } == true
    private fun shell(command: String): String = automation.executeShellCommand(command).use { descriptor ->
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { String(it.readBytes(), Charsets.UTF_8) }
    }

    fun seed(app: Application, bytes: ByteArray, jpeg: Boolean): Seed {
        check(Build.VERSION.SDK_INT == 24 && Build.HARDWARE.contains("ranchu"))
        val filename = "issue176-${System.nanoTime()}." + if (jpeg) "jpg" else "png"
        val cached = File(app.cacheDir, filename)
        cached.writeBytes(bytes)
        try {
            // scripts/android_api24_media.py observes this owned cache filename,
            // copies it through host ADB and asks the platform scanner to index it.
            // API24 UiAutomation cannot invoke setuid run-as. No app storage grant
            // or URI result injection is used; selection still occurs in DocumentsUI.
            val deadline = SystemClock.uptimeMillis() + 15_000
            while (SystemClock.uptimeMillis() < deadline) {
                val rows = shell("content query --uri content://media/external/images/media --projection _id:_display_name")
                val row = rows.lineSequence().firstOrNull { it.contains("_display_name=$filename") }
                val id = row?.let { Regex("_id=(\\d+)").find(it)?.groupValues?.get(1) }
                if (id != null) return Seed(Uri.parse("content://media/external/images/media/$id"), filename)
                SystemClock.sleep(100)
            }
            error("API24 media scanner did not index the owned fixture")
        } finally { assertTrue(cached.delete()) }
    }

    fun remove(seed: Seed) {
        check(seed.uri.toString().matches(Regex("content://media/external/images/media/\\d+")))
        val app = ApplicationProvider.getApplicationContext<Application>()
        val request = File(app.cacheDir, seed.filename + ".cleanup")
        request.writeText(seed.uri.toString())
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (request.exists() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
        assertFalse("Host must verify deletion of the one owned API24 media row", request.exists())
    }

    private fun descendants(n: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { yieldAll(descendants(it)) }
    }
    private fun click(n: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = n
        repeat(4) {
            val value = node ?: return false
            if (value.isClickable && value.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            node = value.parent
        }
        // API24 DocumentsUI grid rows can expose a text node without an
        // accessibility ACTION_CLICK. Tap that exact visible file via system input.
        return tap(n)
    }
    private fun tap(n: AccessibilityNodeInfo): Boolean {
        val bounds = Rect(); n.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        val up = MotionEvent.obtain(now, now + 1, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        return try { automation.injectInputEvent(down, true) && automation.injectInputEvent(up, true) }
        finally { down.recycle(); up.recycle() }
    }
    fun choose(root: AccessibilityNodeInfo, filename: String): Boolean {
        check(root.packageName?.toString() == "com.android.documentsui")
        val nodes = descendants(root).toList()
        // CREATE_DOCUMENT and OPEN_DOCUMENT can share the last provider location.
        // A shell-seeded MediaStore image is exposed by Recent, not necessarily
        // by the DownloadManager root. Select the actual Recent drawer row first.
        nodes.firstOrNull { it.text?.toString() == "Recent" && it.viewIdResourceName == "android:id/title" }
            ?.let { click(it); return false }
        nodes.firstOrNull { it.text?.toString() == filename }?.let { name ->
            if (selectionTapCompleted(filename)) return true
            if (tapRequests[filename] == null) {
                val bounds = Rect(); (name.parent?.parent ?: name).getBoundsInScreen(bounds)
                check(!bounds.isEmpty)
                val app = ApplicationProvider.getApplicationContext<Application>()
                val request = File(app.cacheDir, filename + ".tap")
                request.writeText(JSONObject().put("package", "com.android.documentsui")
                    .put("x", bounds.centerX()).put("y", bounds.centerY()).toString())
                tapRequests[filename] = request
            }
            return false
        }
        // Navigate the real system drawer rather than assuming an initial root.
        nodes.firstOrNull { it.contentDescription?.toString() == "Show roots" }?.let(::click)
        return false
    }
}
