package vn.edu.docintel.android.source

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import org.junit.Assert.*
import org.junit.Test

class SourceBytesTest {
    private class Stream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        var closes = 0
        override fun close() { closes++; super.close() }
    }
    @Test fun exactCapIsAcceptedAndOverflowOrEmptyAlwaysClose() {
        val exact = Stream(byteArrayOf(1, 2, 3, 4))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), SourceBytes.readAndClose(exact, 4) {})
        assertEquals(1, exact.closes)
        for (bytes in listOf(byteArrayOf(), ByteArray(5))) {
            val input = Stream(bytes)
            assertThrows(IOException::class.java) { SourceBytes.readAndClose(input, 4) {} }
            assertEquals(1, input.closes)
        }
    }
    @Test fun zeroBulkReadsMakeProgressAndKeepTheSameCap() {
        val input = object : InputStream() {
            var next = 0
            override fun read(b: ByteArray, off: Int, len: Int) = 0
            override fun read() = if (next < 4) ++next else -1
        }
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), SourceBytes.readAndClose(input, 4) {})
    }
    @Test fun cancellationBeforeOrAfterReadClosesWithoutReturningBytes() {
        for (stopAt in listOf(1, 2, 3)) {
            val input = Stream(ByteArray(4)); var checks = 0
            assertThrows(InterruptedIOException::class.java) {
                SourceBytes.readAndClose(input, 4) { if (++checks == stopAt) throw InterruptedIOException("Canceled") }
            }
            assertEquals(1, input.closes)
        }
    }
    @Test fun readFailuresCloseTheOwnedStream() {
        var closed = false
        val input = object : InputStream() {
            override fun read(): Int = throw IOException("Controlled read failure")
            override fun close() { closed = true }
        }
        assertThrows(IOException::class.java) { SourceBytes.readAndClose(input, 4) {} }
        assertTrue(closed)
    }
}
