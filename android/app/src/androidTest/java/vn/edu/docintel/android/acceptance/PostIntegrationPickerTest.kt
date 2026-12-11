package vn.edu.docintel.android.acceptance

import android.app.Application
import android.content.ContentValues
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Xml
import android.view.accessibility.AccessibilityNodeInfo
import android.view.PixelCopy
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R
import vn.edu.docintel.android.selection.ImagePreview
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** #122 actual system UI; no injected picker result or production changes. */
class PostIntegrationPickerTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(120)).around(compose)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val automation get() = instrumentation.uiAutomation
    private val created = mutableListOf<Uri>()
    private data class Seed(val uri: Uri, val mime: String, val bytes: ByteArray) {
        val sha get() = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
    private fun model() = ViewModelProvider(compose.activity)[SelectionViewModel::class.java]
    private fun state(): SelectionState<ImagePreview> {
        var result: SelectionState<ImagePreview> = SelectionState.Empty
        compose.runOnUiThread { result = model().state }
        return result
    }
    private fun revision(): Long { var r = -1L; compose.runOnUiThread { r = model().selectionRevision }; return r }
    private fun text(id: Int) = compose.activity.getString(id)
    private fun initialize() {
        check(Build.HARDWARE.contains("ranchu")) { "Dedicated synthetic AVD required" }
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[SessionViewModel::class.java]
                .configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173"))
        }
        compose.waitUntil(15_000) {
            var verified = false
            compose.runOnUiThread { verified = ViewModelProvider(compose.activity)[SessionViewModel::class.java].state.verified }
            verified
        }
        compose.waitForIdle()
        assertEquals(SelectionState.Empty, state())
    }
    private fun seed(jpeg: Boolean): Seed {
        val png = instrumentation.context.assets.open("synthetic-invoice.png").use { it.readBytes() }
        val bytes = if (!jpeg) png else {
            val bitmap = checkNotNull(BitmapFactory.decodeByteArray(png, 0, png.size))
            try { ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)); out.toByteArray()
            } } finally { bitmap.recycle() }
        }
        val mime = if (jpeg) "image/jpeg" else "image/png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "issue122-${System.nanoTime()}." + if (jpeg) "jpg" else "png")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            // Newest fixture is the first thumbnail. Verify its returned hash rather than trusting order.
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis() + created.size * 60_000L)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = app.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        created += uri // Track before writing, so a failed write is still cleaned up.
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return Seed(uri, mime, bytes)
    }
    private fun descendants(n: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { yieldAll(descendants(it)) }
    }
    private fun click(n: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = n
        repeat(4) {
            val value = current ?: return false
            if (value.isClickable && value.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            current = value.parent
        }
        return false
    }
    private fun pickerRoot(): AccessibilityNodeInfo? = automation.rootInActiveWindow?.takeIf {
        it.packageName?.toString()?.contains("providers.media") == true
    }
    private fun launchPicker(label: String) {
        compose.onNodeWithText(text(if (state() is SelectionState.Ready) R.string.image_replace else R.string.image_pick))
            .performScrollTo().performClick()
        compose.waitUntil(15_000) { pickerRoot() != null }
        capture(label + "-system-picker")
    }
    private fun select(seed: Seed, label: String) {
        launchPicker(label)
        var chosen = false
        compose.waitUntil(15_000) {
            val root = pickerRoot()
            if (root != null && !chosen) {
                val thumbnail = descendants(root).firstOrNull {
                    it.viewIdResourceName.orEmpty().let { id -> id.contains("icon_thumbnail") || id.contains("photo_thumbnail") }
                }
                if (thumbnail != null) chosen = click(thumbnail)
            }
            chosen
        }
        // Single-select typically returns immediately; some versions require an explicit button.
        compose.waitUntil(10_000) {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString() == app.packageName) true else {
                root?.let { descendants(it).firstOrNull { n ->
                    n.isClickable && n.isEnabled && n.text?.toString() in listOf("Add", "Select", "Done", "Open", "Chọn", "Thêm")
                }?.let(::click) }
                false
            }
        }
        assertReady(seed)
        capture(label + "-preview")
    }
    private fun assertReady(seed: Seed) {
        compose.waitUntil(20_000) { state() is SelectionState.Ready }
        val preview = (state() as SelectionState.Ready).value
        assertEquals(seed.mime, preview.image.mimeType)
        assertEquals(seed.bytes.size.toLong(), preview.image.sizeBytes)
        assertEquals(seed.sha, preview.image.sha256)
        val raw = app.contentResolver.openInputStream(preview.image.uri)!!.use { it.readBytes() }
        assertArrayEquals("Returned URI must grant exact raw input", seed.bytes, raw)
        assertTrue(preview.bitmap.width > 0 && preview.bitmap.height > 0)
        // Decode an independent reference at the documented <=1024px preview sample size.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val expected = checkNotNull(BitmapFactory.decodeByteArray(raw, 0, raw.size, options))
        try { assertTrue("All preview pixels must match independently decoded selected content", expected.sameAs(preview.bitmap)) }
        finally { expected.recycle() }
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).performScrollTo().assertIsDisplayed()
    }
    private fun capture(label: String) {
        // A screenshot may precede the rendered scroll frame even after a semantics assertion.
        // Synchronize UI/event queues; do not use a fixed sleep or retry a failed assertion.
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        automation.waitForIdle(100, 5_000)
        val directory = File(app.cacheDir, "issue122").apply { mkdirs() }
        val root = checkNotNull(automation.rootInActiveWindow)
        val screenshot = if (root.packageName?.toString() == app.packageName) {
            val frame = CountDownLatch(1)
            compose.runOnUiThread {
                val view = compose.activity.window.decorView
                view.viewTreeObserver.registerFrameCommitCallback { frame.countDown() }
                view.postInvalidateOnAnimation()
            }
            assertTrue("App rendered frame was not committed", frame.await(5, TimeUnit.SECONDS))
            val copied = CountDownLatch(1)
            var result = -1
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(compose.activity.window, bitmap, { value -> result = value; copied.countDown() }, Handler(Looper.getMainLooper()))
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
        val value = state()
        val record = JSONObject().put("stage", label).put("system_package", root.packageName)
            .put("captured_at_ms", System.currentTimeMillis())
            .put("selection_revision", revision()).put("state", value.javaClass.simpleName)
            .put("font_scale", compose.activity.resources.configuration.fontScale.toDouble())
            .put("orientation", compose.activity.resources.configuration.orientation)
        if (value is SelectionState.Ready) record.put("sha256", value.value.image.sha256)
            .put("mime", value.value.image.mimeType).put("bytes", value.value.image.sizeBytes)
            .put("preview_width", value.value.bitmap.width).put("preview_height", value.value.bitmap.height)
        File(directory, "$label.json").writeText(record.toString(2), Charsets.UTF_8)
    }
    @After fun removeOnlyCreatedMediaRows() {
        for (uri in created) assertEquals("Only this test's MediaStore row is removed", 1, app.contentResolver.delete(uri, null, null))
    }

    @Test fun actualJpegSelectionGrantsRawBytesAndMatchingPreview() {
        initialize()
        val jpeg = seed(jpeg = true)
        assertEquals(0xff, jpeg.bytes[0].toInt() and 0xff)
        assertEquals(0xd8, jpeg.bytes[1].toInt() and 0xff)
        select(jpeg, "jpeg")
    }

    private fun cancelPicker(label: String) {
        launchPicker(label)
        automation.executeShellCommand("input keyevent BACK").use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }
        compose.waitUntil(10_000) { automation.rootInActiveWindow?.packageName?.toString() == app.packageName }
        compose.waitUntil(15_000) { state() !is SelectionState.Reading }
    }

    @Test fun actualPickerCancelPreservesEmptyAndPreviousSelection() {
        initialize()
        val jpeg = seed(jpeg = true)
        val emptyRevision = revision()
        cancelPicker("cancel-empty")
        assertEquals(SelectionState.Empty, state())
        assertEquals(emptyRevision, revision())
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).assertDoesNotExist()
        select(jpeg, "before-cancel-ready")
        val selected = (state() as SelectionState.Ready).value.image
        val selectedRevision = revision()
        cancelPicker("cancel-ready")
        assertReady(jpeg)
        assertEquals(selected, (state() as SelectionState.Ready).value.image)
        assertEquals(selectedRevision, revision())
        capture("cancel-ready-preserved")
    }

    @Test fun actualPickerReplacementAndClearDoNotRestoreOldImage() {
        initialize()
        val png = seed(jpeg = false)
        select(png, "replace-original-png")
        val firstRevision = revision()
        val firstUri = (state() as SelectionState.Ready).value.image.uri
        val jpeg = seed(jpeg = true)
        assertNotEquals(png.sha, jpeg.sha)
        select(jpeg, "replace-new-jpeg")
        assertNotEquals(firstUri, (state() as SelectionState.Ready).value.image.uri)
        assertEquals(firstRevision + 1, revision())
        compose.onNodeWithText(text(R.string.image_clear)).performScrollTo().performClick()
        assertEquals(SelectionState.Empty, state())
        assertEquals(firstRevision + 2, revision())
        compose.onNodeWithContentDescription(text(R.string.image_preview_description)).assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertEquals(SelectionState.Empty, state())
        assertEquals(firstRevision + 2, revision())
        capture("clear-after-recreation")
    }

    @Test fun actualSelectionSurvivesPortraitLandscapeAndRecreation() {
        initialize()
        val jpeg = seed(jpeg = true)
        select(jpeg, "rotation-original")
        val image = (state() as SelectionState.Ready).value.image
        val selectedRevision = revision()
        val previous = compose.activity.requestedOrientation
        try {
            for ((orientation, expected, label) in listOf(
                Triple(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE, "landscape"),
                Triple(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT, "portrait"),
            )) {
                compose.runOnUiThread { compose.activity.requestedOrientation = orientation }
                compose.waitUntil(15_000) { compose.activity.resources.configuration.orientation == expected && state() is SelectionState.Ready }
                assertReady(jpeg)
                assertEquals(image, (state() as SelectionState.Ready).value.image)
                assertEquals(selectedRevision, revision())
                capture("rotation-$label")
            }
            compose.activityRule.scenario.recreate()
            assertReady(jpeg)
            assertEquals(image, (state() as SelectionState.Ready).value.image)
            assertEquals(selectedRevision, revision())
            capture("rotation-recreated")
        } finally { compose.runOnUiThread { compose.activity.requestedOrientation = previous } }
    }
}
