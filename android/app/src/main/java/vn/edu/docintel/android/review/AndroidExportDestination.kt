package vn.edu.docintel.android.review

import android.content.ContentResolver
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

/** Writes only to the URI returned by CreateDocument. No public filesystem paths or retained JSON. */
class AndroidExportDestination(private val resolver: ContentResolver, private val uri: Uri) : ExportDestination {
    override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
        if (uri.scheme != "content" || bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) throw IOException("Invalid export destination")
        val signal = CancellationSignal()
        val descriptor = AtomicReference<ParcelFileDescriptor?>()
        ReviewIo.run(cancel = {
            signal.cancel()
            try { descriptor.getAndSet(null)?.close() } catch (_: IOException) { /* Already closed. */ }
        }) {
            verify(); signal.throwIfCanceled()
            val opened = resolver.openFileDescriptor(uri, "wt", signal) ?: throw IOException("Export destination unavailable")
            descriptor.set(opened)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(opened).use { output ->
                    var offset = 0
                    while (offset < bytes.size) {
                        verify(); signal.throwIfCanceled()
                        val length = minOf(8192, bytes.size - offset)
                        output.write(bytes, offset, length); offset += length
                    }
                    verify(); signal.throwIfCanceled(); output.flush()
                }
            } finally { descriptor.getAndSet(null)?.close() }
        }
    }
}
