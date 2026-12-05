package vn.edu.docintel.android.selection

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream

object PreviewDecoder {
    fun decode(bytes: ByteArray, mime: String): Bitmap {
        // Android decoders may tolerate truncated content. Require a complete container tail.
        val complete = if (mime == "image/jpeg") {
            bytes.size >= 4 && bytes[bytes.size - 2] == 255.toByte() && bytes.last() == 217.toByte()
        } else {
            bytes.size >= 20 && bytes.takeLast(12).toByteArray().contentEquals(
                byteArrayOf(0, 0, 0, 0, 73, 69, 78, 68, 174.toByte(), 66, 96, 130.toByte()),
            )
        }
        if (!complete) throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        if (mime == "image/png") PngIntegrity.requireComplete(bytes)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outMimeType != mime) throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        options.inSampleSize = ImageRules.sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        try {
            val exif = ByteArrayInputStream(bytes).use { ExifInterface(it) }
            val matrix = Matrix()
            if (exif.isFlipped) matrix.postScale(-1f, 1f)
            matrix.postRotate(exif.rotationDegrees.toFloat())
            if (matrix.isIdentity) return decoded
            val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (oriented !== decoded) decoded.recycle()
            return oriented
        } catch (error: Exception) {
            decoded.recycle()
            throw error
        }
    }
}
