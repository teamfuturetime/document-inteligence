package vn.edu.docintel.android.selection

/** Limits mirror the current backend input contract; metadata is not a size oracle. */
object ImageRules {
    const val MAX_BYTES = 5_242_880
    const val MAX_PIXELS = 16_000_000L
    const val PREVIEW_EDGE = 1024

    fun mime(header: ByteArray, declared: String?): String {
        val actual = when {
            header.size >= 8 && header.take(8).toByteArray().contentEquals(
                byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10),
            ) -> "image/png"
            header.size >= 3 && header[0] == 255.toByte() && header[1] == 216.toByte() && header[2] == 255.toByte() -> "image/jpeg"
            header.isEmpty() -> throw ImageSelectionException(ImageIssue.EMPTY)
            else -> throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        }
        val claimed = declared?.substringBefore(';')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (claimed != null && claimed != actual) throw ImageSelectionException(ImageIssue.UNSUPPORTED_TYPE)
        return actual
    }

    fun sampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) throw ImageSelectionException(ImageIssue.INVALID_IMAGE)
        if (width.toLong() * height > MAX_PIXELS) throw ImageSelectionException(ImageIssue.TOO_MANY_PIXELS)
        var sample = 1
        while ((maxOf(width, height).toLong() + sample - 1) / sample > PREVIEW_EDGE) sample *= 2
        return sample
    }

    fun displayName(value: String?): String? = value?.substringAfterLast('/')?.substringAfterLast('\\')
        ?.filterNot { it.isISOControl() }?.take(120)?.takeIf { it.isNotBlank() }
}
