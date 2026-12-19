package vn.edu.docintel.android.documents

/** Numeric-only paging; filters/search are a separate issue. Backend accepts limit1..100. */
data class PageRequest(val limit: Int = 10, val offset: Int = 0) {
    init { require(limit in 1..100 && offset >= 0) }
    val query get() = "limit=$limit&offset=$offset"
    fun previous(): PageRequest? = if (offset == 0) null else copy(offset = maxOf(0, offset - limit))
    fun next(total: Long): PageRequest? {
        require(total >= 0)
        val next = offset.toLong() + limit
        return if (next >= total || next > Int.MAX_VALUE) null else copy(offset = next.toInt())
    }
}
