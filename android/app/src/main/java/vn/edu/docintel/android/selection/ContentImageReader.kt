package vn.edu.docintel.android.selection

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

/** Use from an IO dispatcher. All streams close here; no provider messages reach UI/logs. */
class ContentImageReader(private val resolver: ContentResolver) : ImageSource {
    override suspend fun read(uri: Uri): ImagePreview {
        try {
            val context = coroutineContext
            context.ensureActive()
            val metadata = ContentMetadataReader.read(resolver, uri)
            val (mime, bytes) = resolver.openInputStream(uri)?.use {
                BoundedImageBytes.read(it, metadata.declaredMime) { context.ensureActive() }
            } ?: throw ImageSelectionException(ImageIssue.UNREADABLE)
            context.ensureActive()
            val bitmap = PreviewDecoder.decode(bytes, mime)
            if (!context.isActiveForPreview()) {
                bitmap.recycle()
                context.ensureActive()
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            return ImagePreview(SelectedImage(uri, mime, metadata.displayName, bytes.size.toLong(), digest), bitmap)
        } catch (error: CancellationException) { throw error
        } catch (error: ImageSelectionException) { throw error
        } catch (_: SecurityException) { throw ImageSelectionException(ImageIssue.PERMISSION_LOST)
        } catch (_: IOException) { throw ImageSelectionException(ImageIssue.UNREADABLE)
        } catch (_: RuntimeException) { throw ImageSelectionException(ImageIssue.PROVIDER_FAILURE) }
    }
}

private fun kotlin.coroutines.CoroutineContext.isActiveForPreview(): Boolean =
    this[kotlinx.coroutines.Job]?.isActive != false
