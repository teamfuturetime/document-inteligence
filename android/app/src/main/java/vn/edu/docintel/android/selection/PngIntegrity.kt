package vn.edu.docintel.android.selection

import java.util.zip.CRC32

/** Check chunk framing/CRCs before Android's deliberately tolerant PNG decoder. */
object PngIntegrity {
    fun requireComplete(bytes: ByteArray) {
        fun invalid(): Nothing = throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        var offset = 8
        var data = false
        var first = true
        while (offset <= bytes.size - 12) {
            fun intAt(at: Int): Long = (0..3).fold(0L) { value, index ->
                (value shl 8) or (bytes[at + index].toLong() and 255)
            }
            val length = intAt(offset)
            if (length > bytes.size - offset - 12L) invalid()
            val count = length.toInt()
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            if (first && (type != "IHDR" || count != 13)) invalid()
            if (!first && type == "IHDR") invalid()
            first = false
            val crc = CRC32().apply { update(bytes, offset + 4, count + 4) }.value
            if (crc != intAt(offset + 8 + count)) invalid()
            if (type == "IDAT") data = true
            offset += count + 12
            if (type == "IEND") {
                if (count != 0 || !data || offset != bytes.size) invalid()
                return
            }
        }
        invalid()
    }
}
