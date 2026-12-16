package vn.edu.docintel.android.acceptance

import android.app.UiAutomation
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.util.Xml
import android.graphics.Rect
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Test-only window lookup: an IME can be active above the actual DocumentsUI window. */
internal object DocumentsUiWindow {
    private val navigation = mutableMapOf<String, String>()
    private fun nodes(n: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { yieldAll(nodes(it)) }
    }
    fun root(automation: UiAutomation): AccessibilityNodeInfo? =
        automation.rootInActiveWindow?.takeIf { it.packageName?.toString() == "com.android.documentsui" }
            ?: automation.windows.asSequence().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .mapNotNull { it.root }.firstOrNull { it.packageName?.toString() == "com.android.documentsui" }

    fun destination(automation: UiAutomation, filename: String): AccessibilityNodeInfo? {
        val root = root(automation) ?: return null
        val visible = nodes(root).toList()
        if (Build.VERSION.SDK_INT == 24 && visible.none { it.isEnabled && it.text?.toString()?.lowercase() in listOf("save", "lưu") }) {
            val key = "$filename@${root.windowId}"
            val drawerOpen = visible.any { it.viewIdResourceName.orEmpty().endsWith(":id/roots_list") || it.text?.toString() in listOf("Save to", "Lưu vào") }
            val target = if (drawerOpen) visible.lastOrNull { it.text?.toString() == "Downloads" && it.viewIdResourceName == "android:id/title" }
                else visible.firstOrNull { it.contentDescription?.toString() == "Show roots" }
            val action = if (target?.text?.toString() == "Downloads") "downloads" else "roots"
            if (target != null && navigation[key] != action) {
                var current: AccessibilityNodeInfo? = target
                var clicked = false
                for (index in 0 until 4) {
                    val node = current ?: break
                    if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        navigation[key] = action
                        clicked = true
                        break
                    }
                    current = node.parent
                }
                if (!clicked) {
                    // Legacy AdapterView drawer rows need a real system tap;
                    // isClickable/ACTION_CLICK are not exposed by this provider.
                    val bounds = Rect(); target.getBoundsInScreen(bounds)
                    if (!bounds.isEmpty) {
                        val now = SystemClock.uptimeMillis()
                        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        val up = MotionEvent.obtain(now, now + 1, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        down.source = InputDevice.SOURCE_TOUCHSCREEN; up.source = InputDevice.SOURCE_TOUCHSCREEN
                        try {
                            if (automation.injectInputEvent(down, true) && automation.injectInputEvent(up, true)) navigation[key] = action
                        } finally { down.recycle(); up.recycle() }
                    }
                }
            }
            return null
        }
        // A drawer can hide the filename node. Navigate first, then require the
        // exact suggested filename before returning the writable destination.
        if (visible.none { it.text?.toString() == filename }) return null
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "issue122").apply { mkdirs() }
        File(directory, "$filename-window-${root.windowId}.xml").writer(Charsets.UTF_8).use { writer ->
            val xml = Xml.newSerializer(); xml.setOutput(writer); xml.startDocument("UTF-8", true)
            fun write(n: AccessibilityNodeInfo) {
                val b = Rect(); n.getBoundsInScreen(b)
                xml.startTag(null, "node")
                for ((key, value) in mapOf("package" to n.packageName, "text" to n.text, "resource-id" to n.viewIdResourceName, "bounds" to b.toShortString())) {
                    xml.attribute(null, key, value?.toString().orEmpty())
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let(::write)
                xml.endTag(null, "node")
            }
            write(root); xml.endDocument()
        }
        return root
    }
}
