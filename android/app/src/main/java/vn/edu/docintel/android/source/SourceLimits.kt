package vn.edu.docintel.android.source

import java.io.IOException

/** Client response budgets, independent of the smaller upload admission budget. */
object SourceLimits {
    const val MAX_BYTES = 64 * 1024 * 1024
    const val MAX_PIXELS = 16_000_000L
    const val PREVIEW_EDGE = 2048
    const val TIMEOUT_MILLIS = 15_000L

    /** Reserve heap for two readers, growing byte buffers, UI and sampled bitmaps. */
    fun downloadBudget(heapBytes: Long = Runtime.getRuntime().maxMemory()): Int {
        require(heapBytes > 0)
        return minOf(MAX_BYTES.toLong(), maxOf(1L, heapBytes / 16)).toInt()
    }

    fun requireFrame(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) {
            throw IOException("Source frame exceeds client limits")
        }
    }

    fun sampleSize(width: Int, height: Int): Int {
        requireFrame(width, height)
        var sample = 1
        while ((maxOf(width, height).toLong() + sample - 1) / sample > PREVIEW_EDGE) sample *= 2
        return sample
    }

    fun requireLength(length: Long) {
        if (length !in 1..MAX_BYTES.toLong()) throw IOException("Source response exceeds client limits")
    }
}
