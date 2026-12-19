package vn.edu.docintel.android.source

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import org.junit.Assert.*
import org.junit.Test

class SourceDecoderTest {
    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try { ByteArrayOutputStream().use { output -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)); output.toByteArray() } }
        finally { bitmap.recycle() }
    }
    @Test fun realAndroidDecoderPreservesFrameAndSamplesLongEdges() {
        val bytes = png(4096, 1024)
        val image = SourceDecoder.decode(bytes, SourceFrame(4096, 1024)) {}
        assertEquals(SourceFrame(4096, 1024), image.frame)
        assertEquals(2048, image.width); assertEquals(512, image.height)
        val drawingReference = image.bitmap
        image.close(); image.close()
        assertFalse(drawingReference.isRecycled)
        assertThrows(IllegalStateException::class.java) { image.bitmap }
    }
    @Test fun rejectsWrongFrameSignatureTruncationAndDamagedChunks() {
        val bytes = png(40, 60)
        assertThrows(IOException::class.java) { SourceDecoder.decode(bytes, SourceFrame(60, 40)) {} }
        for (bad in listOf(byteArrayOf(), bytes.copyOf(bytes.size - 1), bytes.clone().apply { this[0] = 0 }, bytes.clone().apply { this[35] = (this[35].toInt() xor 1).toByte() })) {
            assertThrows(IOException::class.java) { SourceDecoder.decode(bad, SourceFrame(40, 60)) {} }
        }
    }
    @Test fun cancellationBeforeAndAfterDecodeDoesNotPublishAnImage() {
        val bytes = png(40, 60)
        for (stopAt in listOf(1, 2, 3, 4)) {
            var checks = 0
            assertThrows(InterruptedIOException::class.java) {
                SourceDecoder.decode(bytes, SourceFrame(40, 60)) { if (++checks == stopAt) throw InterruptedIOException("Canceled") }
            }
        }
    }
}
