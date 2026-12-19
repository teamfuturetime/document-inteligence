package vn.edu.docintel.android.source

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Takes ownership of the stream. A one-byte probe detects bodies larger than the hard cap. */
object SourceBytes {
    fun readAndClose(input: InputStream, maxBytes: Int = SourceLimits.MAX_BYTES, verify: () -> Unit): ByteArray {
        require(maxBytes in 1..SourceLimits.MAX_BYTES)
        return input.use {
            val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
            val buffer = ByteArray(minOf(maxBytes + 1, 8192))
            while (true) {
                verify()
                val count = it.read(buffer, 0, minOf(buffer.size, maxBytes + 1 - output.size()))
                verify()
                if (count < 0) break
                if (count == 0) {
                    val single = it.read()
                    verify()
                    if (single < 0) break
                    output.write(single)
                } else output.write(buffer, 0, count)
                if (output.size() > maxBytes) throw IOException("Source body exceeds client limits")
            }
            if (output.size() == 0) throw IOException("Empty source image")
            verify()
            output.toByteArray()
        }
    }
}
