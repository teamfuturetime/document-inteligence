package vn.edu.docintel.android.acceptance

import android.app.Application
import android.content.ContentValues
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.UploadViewModel

/** Actual system picker/fallback + native UI upload; dedicated emulator, synthetic input. */
class NativeSystemPickerTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(150)).around(compose)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun models(block: (SessionViewModel, SelectionViewModel, UploadViewModel) -> Unit) = compose.runOnUiThread {
        val models = ViewModelProvider(compose.activity)
        block(models[SessionViewModel::class.java], models[SelectionViewModel::class.java], models[UploadViewModel::class.java])
    }

    @Test fun systemPhotoPickerGrantFlowsToRealNativeOcr() = systemImageUpload(jpeg = false)

    @Test fun systemJpegPickerGrantFlowsToRealNativeOcr() = systemImageUpload(jpeg = true)

    private fun systemImageUpload(jpeg: Boolean) {
        check(Build.HARDWARE.contains("ranchu")) { "Requires the dedicated synthetic emulator" }
        val app = ApplicationProvider.getApplicationContext<Application>()
        val resolver = app.contentResolver
        val png = instrumentation.context.assets.open("synthetic-invoice.png").use { it.readBytes() }
        val bytes = if (!jpeg) png else {
            val bitmap = checkNotNull(BitmapFactory.decodeByteArray(png, 0, png.size))
            try { ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)); out.toByteArray()
            } } finally { bitmap.recycle() }
        }
        val expectedHash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (!jpeg) assertEquals("e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969", expectedHash)
        val mime = if (jpeg) "image/jpeg" else "image/png"
        val legacy = if (Build.VERSION.SDK_INT == 24) Api24PickerMedia.seed(app, bytes, jpeg) else null
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "docintel-development-invoice." + if (jpeg) "jpg" else "png")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = legacy?.uri ?: checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            if (legacy == null) {
            resolver.openOutputStream(uri)!!.use { output ->
                output.write(bytes)
            }
            if (Build.VERSION.SDK_INT >= 29) resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            models { session, _, _ -> session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
            compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.verified }; ready }
            compose.onNodeWithText("Tên đăng nhập").performScrollTo().performTextInput("alpha")
            compose.onNodeWithText("Mật khẩu").performScrollTo().performTextInput("synthetic-passphrase-96")
            compose.onNodeWithText("Đăng nhập").performScrollTo().performClick()
            compose.waitUntil(15_000) { var ready = false; models { session, _, _ -> ready = session.state.ownerId != null }; ready }
            compose.waitForIdle()
            compose.onNodeWithText("Chọn ảnh PNG/JPEG").performScrollTo().performClick()
            val deadline = SystemClock.uptimeMillis() + 15_000
            var clicked = false
            var capturedPicker = false
            while (!clicked && SystemClock.uptimeMillis() < deadline) {
                if (legacy != null && Api24PickerMedia.selectionTapCompleted(legacy.filename)) clicked = true
                val root = instrumentation.uiAutomation.rootInActiveWindow
                if (root != null && legacy != null && root.packageName?.toString() == "com.android.documentsui") {
                    if (!capturedPicker) {
                        UiAcceptanceArtifacts.capture(compose.activity, "issue176-${if (jpeg) "jpeg" else "png"}-system-picker")
                        capturedPicker = true
                    }
                    clicked = Api24PickerMedia.choose(root, legacy.filename)
                } else if (root != null && root.packageName?.toString()?.contains("providers.media") == true) {
                    val image = findImage(root)
                    if (image != null) clicked = click(image)
                }
                if (!clicked) SystemClock.sleep(100)
            }
            assertTrue("System picker did not expose the seeded image", clicked)
            // Some picker versions require a final Select/Add button after choosing a thumbnail.
            val closeDeadline = SystemClock.uptimeMillis() + 10_000
            while (SystemClock.uptimeMillis() < closeDeadline) {
                val root = instrumentation.uiAutomation.rootInActiveWindow
                if (root?.packageName?.toString() == app.packageName) break
                if (root != null) for (label in listOf("Add", "Select", "Done", "Open", "Chọn", "Thêm")) {
                    root.findAccessibilityNodeInfosByText(label).firstOrNull { it.text?.toString() == label && it.isClickable }?.let { click(it) }
                }
                SystemClock.sleep(100)
            }
            compose.waitUntil(20_000) { var ready = false; models { session, selection, _ -> ready = session.state.verified && selection.state is SelectionState.Ready }; ready }
            models { _, selection, _ ->
                val selected = (selection.state as SelectionState.Ready).value.image
                assertEquals(expectedHash, selected.sha256)
                assertEquals(mime, selected.mimeType)
                assertEquals(bytes.size.toLong(), selected.sizeBytes)
            }
            UiAcceptanceArtifacts.capture(compose.activity, "issue176-${if (jpeg) "jpeg" else "png"}-selected",
                JSONObject().put("input_sha256", expectedHash).put("input_bytes", bytes.size).put("mime", mime))
            File(app.cacheDir, "issue122").apply { mkdirs() }.resolve("issue176-input." + if (jpeg) "jpg" else "png").writeBytes(bytes)
            compose.onNodeWithText("Gửi ảnh để xử lý").performScrollTo().performClick()
            compose.waitUntil(90_000) { var done = false; models { _, _, upload -> done = upload.state.phase in setOf(UploadPhase.SUCCEEDED, UploadPhase.ERROR, UploadPhase.FAILED) }; done }
            models { _, _, upload -> assertEquals(UploadPhase.SUCCEEDED, upload.state.phase) }
            val observed = JSONObject()
            models { _, _, upload ->
                val result = checkNotNull(upload.state.result)
                assertEquals(expectedHash, result.sha256)
                assertEquals("succeeded", result.status)
                observed.put("document_id", result.documentId).put("run_id", result.runId)
                    .put("status", result.status).put("input_sha256", expectedHash)
                File(app.cacheDir, "issue122/issue176-native-${if (jpeg) "jpeg" else "png"}-document.json")
                    .writeText(JSONObject(result.payload).toString(2), Charsets.UTF_8)
            }
            compose.onNodeWithText("OCR đã hoàn tất").performScrollTo().assertIsDisplayed()
            UiAcceptanceArtifacts.capture(compose.activity, "issue176-${if (jpeg) "jpeg" else "png"}-ocr-complete",
                observed.put("input_bytes", bytes.size).put("mime", mime))
            instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                try { File(app.cacheDir, "issue100-system-picker-result.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
                finally { bitmap.recycle() }
            }
            compose.onNodeWithText("Đăng xuất").performScrollTo().performClick()
        } finally { if (legacy != null) Api24PickerMedia.remove(legacy) else resolver.delete(uri, null, null) }
    }

    private fun findImage(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val bounds = Rect(); node.getBoundsInScreen(bounds)
        val name = node.viewIdResourceName.orEmpty()
        if (name.contains("icon_thumbnail") || name.contains("photo_thumbnail") ||
            (node.className?.toString() == "android.widget.ImageView" && bounds.width() > 100 && bounds.height() > 100 && bounds.top > 200)) return node
        for (index in 0 until node.childCount) node.getChild(index)?.let { child -> findImage(child)?.let { return it } }
        return null
    }
    private fun click(value: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = value
        repeat(4) {
            if (node?.isClickable == true && node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
            node = node?.parent
        }
        return false
    }
}
