package vn.edu.docintel.android.acceptance

import android.app.UiAutomation
import android.os.Build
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
    fun root(automation: UiAutomation): AccessibilityNodeInfo? {
        val roots = (automation.windows.mapNotNull { it.root } + listOfNotNull(automation.rootInActiveWindow))
            .filter { it.packageName?.toString() == "com.android.documentsui" }
        // A drawer/popup window may be separate from the focused Activity/IME.
        return roots.firstOrNull { candidate -> nodes(candidate).any { it.text?.toString() in listOf("Save to", "Lưu vào") } }
            ?: roots.firstOrNull()
    }

    fun destination(automation: UiAutomation, filename: String): AccessibilityNodeInfo? {
        // Read settled system-window geometry, not intermediate drawer-animation
        // bounds. Use the same accessibility idle barrier as artifact capture.
        automation.waitForIdle(100, 5_000)
        val root = root(automation) ?: return null
        val visible = nodes(root).toList()
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val diagnosticDirectory = File(appContext.cacheDir, "issue122").apply { mkdirs() }
        File(diagnosticDirectory, "issue176-root-navigation-$filename.json").writeText(
            org.json.JSONObject().put("filename", filename).put("window", root.windowId)
                .put("navigation", navigation.toString())
                .put("windows", org.json.JSONArray(automation.windows.map { w ->
                    org.json.JSONObject().put("id", w.id).put("type", w.type).put("layer", w.layer)
                        .put("package", w.root?.packageName?.toString())
                        .put("texts", org.json.JSONArray(w.root?.let { nodes(it).mapNotNull { n -> n.text?.toString() }.toList() } ?: emptyList<String>()))
                })).put("nodes", org.json.JSONArray(visible.map { n ->
                    val rect = Rect(); n.getBoundsInScreen(rect)
                    org.json.JSONObject().put("text", n.text?.toString()).put("description", n.contentDescription?.toString())
                        .put("id", n.viewIdResourceName).put("enabled", n.isEnabled).put("bounds", rect.toShortString())
                })).toString(2), Charsets.UTF_8,
        )
        if (Build.VERSION.SDK_INT == 24 && visible.none { it.isEnabled && it.text?.toString()?.lowercase() in listOf("save", "lưu") }) {
            val key = "$filename@${root.windowId}"
            val drawer = visible.firstOrNull {
                val rect = Rect(); it.getBoundsInScreen(rect)
                it.viewIdResourceName == "com.android.documentsui:id/drawer_roots" && !rect.isEmpty && rect.left >= 0
            }
            // Recent also has a Downloads shortcut. It must never be mistaken
            // for the Downloads root inside the actual drawer subtree.
            val target = if (drawer != null) nodes(drawer).firstOrNull { it.text?.toString() == "Downloads" }
                else visible.firstOrNull { it.contentDescription?.toString() == "Show roots" }
            val action = if (target?.text?.toString() == "Downloads") "downloads" else "roots"
            if (target != null && navigation[key] != action) {
                // An AdapterView ancestor can acknowledge ACTION_CLICK without
                // selecting this row. Tap the observed root label itself once.
                val bounds = Rect(); target.getBoundsInScreen(bounds)
                if (!bounds.isEmpty) {
                    File(diagnosticDirectory, "issue176-root-actions-$filename.txt").appendText("$action ${bounds.toShortString()}\n", Charsets.UTF_8)
                    automation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use { descriptor ->
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                    if (action == "downloads") {
                        // On this legacy DocumentsUI, touch focuses the root row;
                        // keyboard activation opens it (also used by picker rows).
                        automation.executeShellCommand("input keyevent KEYCODE_DPAD_CENTER").use { descriptor ->
                            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                        }
                        File(diagnosticDirectory, "issue176-root-actions-$filename.txt").appendText("activate KEYCODE_DPAD_CENTER\n", Charsets.UTF_8)
                    }
                    navigation[key] = action
                    automation.waitForIdle(100, 5_000)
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
