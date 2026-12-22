package vn.edu.docintel.android.invoice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityEvent
import androidx.test.platform.app.InstrumentationRegistry
import java.io.Closeable
import java.util.concurrent.TimeoutException
import org.junit.Assert.*
import vn.edu.docintel.android.acceptance.DocumentsUiWindow

/** Actual system picker. Newly granted URIs identify only the file created by this test. */
internal class InvoiceExportDocumentsUi(private val resolver: ContentResolver) : Closeable {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val originalFlags = automation.serviceInfo.flags
    private val before = grants()
    private val owned = linkedMapOf<Uri, String>()
    init {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
    }
    fun await(filename: String, wait: (Long, () -> Boolean) -> Unit) {
        wait(15000) { DocumentsUiWindow.destination(automation, filename) != null }
    }
    fun cancel() {
        // A retained accessibility window can outlive DocumentsUI's closing animation.
        // Consult the resumed Activity so a second Back never finishes our own Activity.
        repeat(2) {
            if (!chooserResumed()) return
            try {
                automation.executeAndWaitForEvent({
                    automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                }, { event -> event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                    event.packageName?.toString() == "vn.edu.docintel.android" }, 3000)
            } catch (_: TimeoutException) { /* The first Back may only dismiss the filename IME. */ }
        }
    }
    fun save() {
        val root = checkNotNull(DocumentsUiWindow.root(automation))
        val button = nodes(root).firstOrNull { it.isEnabled && it.isClickable &&
            (it.viewIdResourceName == "com.android.documentsui:id/action_menu_select" || it.text?.toString()?.lowercase() in listOf("save", "lưu")) }
        assertNotNull("Actual DocumentsUI Save action", button)
        assertTrue(button!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
    fun created(filename: String): Uri {
        val candidates = (grants() - before).filter { uri ->
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0) == filename
                } == true
            }.getOrDefault(false)
        }
        assertEquals("Exactly one newly granted document with the suggested filename", 1, candidates.size)
        check(Regex("document-[0-9a-f]{32}-r[1-9][0-9]*\\.json").matches(filename))
        assertTrue("New document is in the selected Downloads root", fileExists(filename))
        return candidates.single().also { owned[it] = filename }
    }
    fun read(uri: Uri): ByteArray {
        check(owned.containsKey(uri))
        return checkNotNull(resolver.openInputStream(uri)).use { it.readBytes() }
    }
    private fun grants(): Set<Uri> {
        val text = shell("dumpsys activity permissions")
        return Regex("""content://[^\s\]})>,\"]+""").findAll(text).map { Uri.parse(it.value) }
            .filter { it.authority?.contains("documents") == true }.toSet()
    }
    private fun shell(command: String): String = automation.executeShellCommand(command).use { descriptor ->
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
    }
    private fun chooserResumed(): Boolean = shell("dumpsys activity activities").lineSequence()
        .any { ("mResumedActivity" in it || "topResumedActivity" in it) && "com.android.documentsui/" in it }
    // UiAutomation executes argv directly on API24, not a shell language interpreter.
    private fun fileExists(filename: String) = shell("ls -ld /sdcard/Download/$filename").trim().let {
        it.startsWith("-") && it.endsWith("/sdcard/Download/$filename")
    }
    private fun nodes(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(nodes(it)) }
    }
    override fun close() {
        try {
            for ((uri, filename) in owned) {
                assertTrue("Delete only this test's newly created document", DocumentsContract.deleteDocument(resolver, uri))
                // Deletion revokes the URI grant, so opening it may correctly throw
                // SecurityException rather than FileNotFoundException on API24.
                assertFalse("Independent physical-file absence check", fileExists(filename))
                assertFalse("Deleted document grant must be revoked", uri in grants())
            }
        } finally { automation.serviceInfo = automation.serviceInfo.apply { flags = originalFlags } }
    }
}
