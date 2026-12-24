package vn.edu.docintel.android.invoice

/** Viewport-only row-major traversal. Row identities and the editor payload are never changed. */
object InvoiceCellNavigation {
    val columns: List<String> = java.util.Collections.unmodifiableList(InvoiceMapping.COLUMNS.toList())

    fun move(rows: List<String>, current: InvoiceAddress?, backwards: Boolean = false): InvoiceAddress? {
        if (rows.isEmpty()) return null
        if (current == null) return if (backwards) null else InvoiceAddress(columns.first(), rows.first())
        val row = rows.indexOf(current.rowId)
        val column = columns.indexOf(current.field)
        // A deleted row or stale address is not an index into the replacement draft.
        if (row < 0 || column < 0) return null
        val target = row * columns.size + column + if (backwards) -1 else 1
        if (target !in 0 until rows.size * columns.size) return null
        return InvoiceAddress(columns[target % columns.size], rows[target / columns.size])
    }
}
