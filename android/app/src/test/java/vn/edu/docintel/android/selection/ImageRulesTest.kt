package vn.edu.docintel.android.selection

import org.junit.Assert.*
import org.junit.Test

class ImageRulesTest {
    private val png = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)
    private val jpeg = byteArrayOf(255.toByte(), 216.toByte(), 255.toByte())
    private fun issue(expected: ImageIssue, block: () -> Unit) {
        try { block(); fail("Expected rejection") } catch (error: ImageSelectionException) { assertEquals(expected, error.issue) }
    }
    @Test fun signatureAndMimeMustAgree() {
        assertEquals("image/png", ImageRules.mime(png, " IMAGE/PNG; ignored=1"))
        assertEquals("image/jpeg", ImageRules.mime(jpeg, null))
        issue(ImageIssue.UNSUPPORTED_TYPE) { ImageRules.mime(png, "image/jpeg") }
        issue(ImageIssue.UNSUPPORTED_TYPE) { ImageRules.mime(jpeg, "image/heic") }
    }
    @Test fun emptyAndTruncatedHeadersFail() {
        issue(ImageIssue.EMPTY) { ImageRules.mime(byteArrayOf(), null) }
        issue(ImageIssue.INVALID_IMAGE) { ImageRules.mime(png.copyOf(7), null) }
    }
    @Test fun samplingBoundsPixelsAndPreview() {
        assertEquals(1, ImageRules.sampleSize(100, 90))
        assertEquals(4, ImageRules.sampleSize(2400, 1000))
        issue(ImageIssue.TOO_MANY_PIXELS) { ImageRules.sampleSize(Int.MAX_VALUE, Int.MAX_VALUE) }
        issue(ImageIssue.INVALID_IMAGE) { ImageRules.sampleSize(0, 100) }
    }
    @Test fun metadataNamesAreOptionalAndBounded() {
        assertNull(ImageRules.displayName(null))
        assertEquals("test.png", ImageRules.displayName("/private/\ntest.png"))
        assertEquals(120, ImageRules.displayName("a".repeat(200))!!.length)
    }
}
