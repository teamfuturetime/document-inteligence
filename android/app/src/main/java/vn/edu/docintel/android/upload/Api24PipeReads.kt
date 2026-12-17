package vn.edu.docintel.android.upload

import android.content.res.AssetFileDescriptor
import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** FileChannel close signals its blocked reader on API24; ordinary stream close does not. */
internal fun api24PipeReads(stream: InputStream, descriptor: AssetFileDescriptor, work: InputReadWork): InputStream {
    if (Build.VERSION.SDK_INT != 24) return stream
    try {
        if (!OsConstants.S_ISFIFO(Os.fstat(descriptor.parcelFileDescriptor.fileDescriptor).st_mode)) return stream
    } catch (failure: ErrnoException) {
        throw IOException("Image pipe inspection failed", failure)
    }
    val channel = (stream as? FileInputStream)?.channel ?: throw IOException("Image pipe stream is not file-backed")
    work.own(channel)
    return object : InputStream() {
        // createInputStream already applied the asset's start offset; preserve its length bound too.
        private var remaining = descriptor.declaredLength

        override fun read(): Int {
            val byte = ByteArray(1)
            return if (read(byte, 0, 1) < 0) -1 else byte[0].toInt() and 255
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
            if (length == 0) return 0
            if (remaining == 0L) return -1
            work.check()
            val bounded = if (remaining < 0) length else minOf(length.toLong(), remaining).toInt()
            val count = channel.read(ByteBuffer.wrap(buffer, offset, bounded))
            if (count > 0 && remaining >= 0) remaining -= count
            return count
        }
    }
}
