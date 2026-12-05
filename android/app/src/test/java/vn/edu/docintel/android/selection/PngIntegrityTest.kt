package vn.edu.docintel.android.selection

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import org.junit.Assert.*
import org.junit.Test

class PngIntegrityTest {
    private fun chunk(type: String, content: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).apply {
            writeInt(content.size); writeBytes(type); write(content)
            writeInt(CRC32().apply { update(type.toByteArray()); update(content) }.value.toInt())
        }
    }.toByteArray()
    private fun png() = byteArrayOf(137.toByte(),80,78,71,13,10,26,10) +
        chunk("IHDR", ByteArray(13)) + chunk("IDAT", byteArrayOf(1)) + chunk("IEND", byteArrayOf())
    @Test fun completeFramingAcceptedWithoutClaimingDecodeSuccess() { PngIntegrity.requireComplete(png()) }
    @Test fun checksumDamageIsRejected() {
        val bytes = png(); bytes[20] = 1
        assertThrows(ImageSelectionException::class.java) { PngIntegrity.requireComplete(bytes) }
    }
    @Test fun truncatedAndOversizedChunkLengthsAreRejected() {
        assertThrows(ImageSelectionException::class.java) { PngIntegrity.requireComplete(png().dropLast(1).toByteArray()) }
        val bytes = png(); bytes[8] = 127
        assertThrows(ImageSelectionException::class.java) { PngIntegrity.requireComplete(bytes) }
    }
}
