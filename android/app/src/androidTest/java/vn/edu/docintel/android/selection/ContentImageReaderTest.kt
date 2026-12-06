package vn.edu.docintel.android.selection

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContentImageReaderTest {
    private val reader = ContentImageReader(ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver)
    private fun uri(kind: String) = Uri.parse("content://vn.edu.docintel.android.test.images/$kind")
    private fun issue(kind: String, expected: ImageIssue) = runBlocking {
        try { reader.read(uri(kind)); fail("Expected $expected") }
        catch (error: ImageSelectionException) { assertEquals(expected, error.issue) }
    }
    @Test fun pngAndJpegHaveRealDecodedPreviewsAndActualSizes() = runBlocking {
        for ((kind, mime) in listOf("png" to "image/png", "jpeg" to "image/jpeg")) {
            val preview = reader.read(uri(kind))
            assertEquals(mime, preview.image.mimeType)
            assertEquals(160, preview.bitmap.width)
            assertTrue(preview.image.sizeBytes > 1)
            assertEquals(64, preview.image.sha256.length)
            assertFalse(preview.image.toString().contains("content://"))
            preview.bitmap.recycle()
        }
    }
    @Test fun absentMetadataStillUsesSignature() = runBlocking {
        val preview = reader.read(uri("no-metadata"))
        assertNull(preview.image.displayName); assertEquals("image/png", preview.image.mimeType)
        preview.bitmap.recycle()
    }
    @Test fun largePreviewIsSampledBeforeAllocation() = runBlocking {
        val preview = reader.read(uri("large"))
        assertTrue(preview.bitmap.width <= ImageRules.PREVIEW_EDGE)
        assertTrue(preview.bitmap.height <= ImageRules.PREVIEW_EDGE)
        preview.bitmap.recycle()
    }
    @Test fun exifOrientationIsApplied() = runBlocking {
        val preview = reader.read(uri("rotated"))
        assertEquals(100, preview.bitmap.width); assertEquals(160, preview.bitmap.height)
        preview.bitmap.recycle()
    }
    @Test fun mismatchedMimeIsRejected() { issue("mismatch", ImageIssue.UNSUPPORTED_TYPE) }
    @Test fun emptyStreamIsRejected() { issue("empty", ImageIssue.EMPTY) }
    @Test fun corruptImageIsRejected() { issue("corrupt", ImageIssue.INVALID_IMAGE) }
    @Test fun falseProviderSizeCannotBypassActualLimit() { issue("oversize", ImageIssue.TOO_LARGE) }
    @Test fun providerSecurityFailureIsRecoverable() { issue("denied", ImageIssue.PERMISSION_LOST) }
    @Test fun providerRuntimeFailureIsRecoverable() { issue("failure", ImageIssue.PROVIDER_FAILURE) }
    @Test fun privateProviderEnforcesRealCrossUidPermission() = runBlocking {
        try {
            reader.read(Uri.parse("content://vn.edu.docintel.android.test.private/png"))
            fail("Private provider should deny target app UID")
        } catch (error: ImageSelectionException) { assertEquals(ImageIssue.PERMISSION_LOST, error.issue) }
    }
    @Test fun fileUrisAreRejectedWithoutFilesystemLookup() = runBlocking {
        try { reader.read(Uri.parse("file:///not-an-authorized-input")); fail("file URI accepted") }
        catch (error: ImageSelectionException) { assertEquals(ImageIssue.UNREADABLE, error.issue) }
    }
}
