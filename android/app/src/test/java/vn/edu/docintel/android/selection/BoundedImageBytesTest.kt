package vn.edu.docintel.android.selection

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class BoundedImageBytesTest {
    private val signature = byteArrayOf(255.toByte(), 216.toByte(), 255.toByte(), 0, 0, 0, 0, 0)
    @Test fun exactLimitIsAcceptedButOneMoreByteFails() {
        val bytes = ByteArray(ImageRules.MAX_BYTES)
        signature.copyInto(bytes)
        assertEquals(bytes.size, BoundedImageBytes.read(ByteArrayInputStream(bytes), null).second.size)
        try {
            BoundedImageBytes.read(ByteArrayInputStream(bytes + 0), null)
            fail("Oversize stream accepted")
        } catch (error: ImageSelectionException) { assertEquals(ImageIssue.TOO_LARGE, error.issue) }
    }
    @Test fun zeroLengthReadCannotSpinAndCallerRetainsOwnership() {
        var closed = false
        val input = object : ByteArrayInputStream(signature) {
            override fun read(b: ByteArray, off: Int, len: Int) = 0
            override fun close() { closed = true }
        }
        assertArrayEquals(signature, BoundedImageBytes.read(input, null).second)
        assertFalse(closed)
    }
    @Test fun readFailureIsNotSuccessfulPartialContent() {
        val input = object : ByteArrayInputStream(signature) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("synthetic failure")
        }
        assertThrows(IOException::class.java) { BoundedImageBytes.read(input, null) }
    }
    @Test fun cancellationCheckpointRunsDuringRead() {
        var checks = 0
        assertThrows(IllegalStateException::class.java) {
            BoundedImageBytes.read(ByteArrayInputStream(signature), null) { if (++checks == 9) error("cancel") }
        }
    }
}
