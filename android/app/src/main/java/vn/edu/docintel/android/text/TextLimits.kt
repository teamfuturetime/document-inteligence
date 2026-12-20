package vn.edu.docintel.android.text

/** Backend string capacities count Unicode code points, independently of UTF-8 byte budgets. */
internal fun String.withinCodePointLimit(limit: Int): Boolean = codePointCount(0, length) <= limit
