package vn.edu.docintel.android.selection

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Caller owns/closes the stream. Peek at signature before allocating a bounded payload. */
object BoundedImageBytes {
    fun read(input: InputStream, declaredMime: String?, checkCancelled: () -> Unit = {}): Pair<String, ByteArray> {
        val header = ByteArrayOutputStream(8)
        repeat(8) {
            checkCancelled()
            val value = input.read()
            if (value >= 0) header.write(value)
        }
        val mime = ImageRules.mime(header.toByteArray(), declaredMime)
        val output = ByteArrayOutputStream()
        output.write(header.toByteArray())
        val buffer = ByteArray(8192)
        while (true) {
            checkCancelled()
            val count = input.read(buffer, 0, minOf(buffer.size, ImageRules.MAX_BYTES + 1 - output.size()))
            if (count < 0) break
            if (count == 0) {
                val value = input.read()
                if (value < 0) break
                output.write(value)
            } else output.write(buffer, 0, count)
            if (output.size() > ImageRules.MAX_BYTES) throw ImageSelectionException(ImageIssue.TOO_LARGE)
        }
        return mime to output.toByteArray()
    }
}
