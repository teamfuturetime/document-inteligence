package vn.edu.docintel.android.upload

import android.content.ContentResolver
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import vn.edu.docintel.android.selection.BoundedImageBytes
import vn.edu.docintel.android.selection.ContentMetadataReader
import vn.edu.docintel.android.selection.SelectedImage

/** Reopens exactly the selected encoded snapshot; no URI-path conversion or preview upload. */
class UploadInput(private val resolver: ContentResolver) {
    suspend fun read(image: SelectedImage): ByteArray {
        val context = coroutineContext
        context.ensureActive()
        val metadata = ContentMetadataReader.read(resolver, image.uri)
        val (mime, bytes) = resolver.openInputStream(image.uri)?.use {
            BoundedImageBytes.read(it, metadata.declaredMime) { context.ensureActive() }
        } ?: throw IOException("Selected input is no longer readable")
        try {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (mime != image.mimeType || bytes.size.toLong() != image.sizeBytes || digest != image.sha256) {
                throw InputChangedException()
            }
            context.ensureActive()
            return bytes
        } catch (failure: Exception) { bytes.fill(0); throw failure }
    }
}

class InputChangedException : IOException("Selected input changed; choose the image again")
