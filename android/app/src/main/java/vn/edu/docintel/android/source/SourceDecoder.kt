package vn.edu.docintel.android.source

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.IOException
import vn.edu.docintel.android.selection.ImageSelectionException
import vn.edu.docintel.android.selection.PngIntegrity

/** Backend PNGs are already oriented. Applying input-file EXIF again would break evidence geometry. */
object SourceDecoder {
    private val signature = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)

    fun decode(bytes: ByteArray, frame: SourceFrame, verify: () -> Unit): BitmapSourceImage {
        verify(); SourceLimits.requireLength(bytes.size.toLong())
        if (bytes.size < signature.size || !bytes.copyOfRange(0, signature.size).contentEquals(signature)) {
            throw IOException("Invalid source PNG signature")
        }
        try { PngIntegrity.requireComplete(bytes) }
        catch (_: ImageSelectionException) { throw IOException("Invalid source PNG container") }
        verify()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outMimeType != "image/png" || options.outWidth != frame.width || options.outHeight != frame.height) {
            throw IOException("Source image does not match its coordinate frame")
        }
        options.inSampleSize = SourceLimits.sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false; options.inPreferredConfig = Bitmap.Config.ARGB_8888
        verify()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw IOException("Invalid normalized source image")
        try {
            verify()
            if (decoded.width !in 1..SourceLimits.PREVIEW_EDGE || decoded.height !in 1..SourceLimits.PREVIEW_EDGE) {
                throw IOException("Decoded source exceeds preview limits")
            }
            return BitmapSourceImage(decoded, frame)
        } catch (failure: Exception) { decoded.recycle(); throw failure }
    }
}
