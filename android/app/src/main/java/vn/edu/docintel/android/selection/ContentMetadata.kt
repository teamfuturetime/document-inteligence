package vn.edu.docintel.android.selection

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

data class ContentMetadata(val declaredMime: String?, val displayName: String?)

object ContentMetadataReader {
    fun read(resolver: ContentResolver, uri: Uri): ContentMetadata {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw ImageSelectionException(ImageIssue.UNREADABLE)
        val mime = resolver.getType(uri)
        val name = try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getString(index) else null
            }
        } catch (_: UnsupportedOperationException) { null }
        // Provider size is deliberately unused: admission uses the actual bounded stream.
        return ContentMetadata(mime, ImageRules.displayName(name))
    }
}
