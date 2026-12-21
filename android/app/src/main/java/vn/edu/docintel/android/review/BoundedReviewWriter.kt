package vn.edu.docintel.android.review

/** A local rejection, raised before admitting a write to the transport. */
class ReviewPayloadTooLargeException : IllegalArgumentException("Review payload exceeds 65536 bytes")

/** Bounded construction avoids allocating a whole expanded 200-row JSON string. */
internal class BoundedReviewWriter private constructor() {
    private val buffer = ByteArray(ReviewRequests.MAX_BYTES)
    private var used = 0

    fun append(fragment: String) {
        val bytes = fragment.toByteArray(Charsets.UTF_8)
        try {
            if (bytes.size > buffer.size - used) throw ReviewPayloadTooLargeException()
            bytes.copyInto(buffer, used)
            used += bytes.size
        } finally { bytes.fill(0) }
    }

    companion object {
        fun body(write: BoundedReviewWriter.() -> Unit): ByteArray {
            val writer = BoundedReviewWriter()
            return try { writer.write(); writer.buffer.copyOf(writer.used) }
            finally { writer.buffer.fill(0) }
        }
    }
}
