package vn.edu.docintel.android.source

import android.graphics.Bitmap
import java.util.concurrent.atomic.AtomicReference

/** The state owner closes its RAM reference on context loss; no disk cache or SavedState. */
interface SourceImage : AutoCloseable {
    val frame: SourceFrame
    val width: Int
    val height: Int
}

class BitmapSourceImage internal constructor(bitmap: Bitmap, override val frame: SourceFrame) : SourceImage {
    private val owned = AtomicReference<Bitmap?>(bitmap)
    override val width = bitmap.width
    override val height = bitmap.height
    val bitmap: Bitmap get() = checkNotNull(owned.get()) { "Source image is closed" }

    // A previous composition may still be drawing its Bitmap. Drop ownership, do not recycle it.
    override fun close() { owned.set(null) }
    override fun toString() = "BitmapSourceImage[${width}x$height,content redacted]"
}
