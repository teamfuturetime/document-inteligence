package vn.edu.docintel.android.upload

import android.content.ContentResolver
import android.provider.OpenableColumns
import java.io.IOException
import java.security.MessageDigest
import vn.edu.docintel.android.selection.BoundedImageBytes
import vn.edu.docintel.android.selection.ImageIssue
import vn.edu.docintel.android.selection.ImageSelectionException
import vn.edu.docintel.android.selection.SelectedImage

/** Reopens exactly the selected encoded snapshot; no URI-path conversion or preview upload. */
class UploadInput(private val resolver: ContentResolver) {
    suspend fun read(image: SelectedImage): ByteArray = readInput { work ->
        if (image.uri.scheme != ContentResolver.SCHEME_CONTENT) throw ImageSelectionException(ImageIssue.UNREADABLE)
        work.check()
        // A synchronous provider client keeps MIME work inside the quarantine too;
        // ContentResolver.getType may abandon an asynchronous provider callback.
        val provider = resolver.acquireUnstableContentProviderClient(image.uri)
            ?: throw IOException("Selected provider is no longer available")
        work.own(provider)
        work.check()
        val declaredMime = provider.getType(image.uri)
        work.check()
        // Recheck provider/query permission, without trusting advertised size or filename.
        val cursor = try {
            provider.query(image.uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null, work.signal)
        } catch (_: UnsupportedOperationException) { null }
        cursor?.let { work.own(it).close() }
        work.check()
        val descriptor = provider.openTypedAssetFileDescriptor(image.uri, "*/*", null, work.signal)
            ?: throw IOException("Selected input is no longer readable")
        work.own(descriptor)
        work.check()
        val stream = descriptor.createInputStream()
        work.own(stream)
        work.check()
        val reader = api24PipeReads(stream, descriptor, work)
        val (mime, bytes) = BoundedImageBytes.read(reader, declaredMime, work::check)
        try {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (mime != image.mimeType || bytes.size.toLong() != image.sizeBytes || digest != image.sha256) {
                throw InputChangedException()
            }
            work.check()
            bytes
        } catch (failure: Exception) { bytes.fill(0); throw failure }
    }
}

class InputChangedException : IOException("Selected input changed; choose the image again")
