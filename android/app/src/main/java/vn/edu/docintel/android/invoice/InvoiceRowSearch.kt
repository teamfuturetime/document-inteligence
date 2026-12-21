package vn.edu.docintel.android.invoice

import java.text.Normalizer
import java.util.Collections
import java.util.Locale
import vn.edu.docintel.android.upload.DocumentValue

/** Read-only projection: keeps draft order/identity and never filters persisted rows. */
object InvoiceRowSearch {
    fun matches(base: InvoiceSnapshot, edits: InvoiceEdits, query: String): List<InvoiceAddress> {
        val needle = searchable(query)
        if (needle.isEmpty()) return emptyList()
        val machine = base.machine.rows.associateBy { it.rowId }
        return Collections.unmodifiableList(edits.rows.mapNotNull { row ->
            listOf("product_code", "product_name").firstOrNull { field ->
                val text = if (row.cells.containsKey(field)) row.cells.getValue(field).reviewedValue
                    else (machine[row.rowId]?.cells?.get(field)?.normalizedValue as? DocumentValue.Text)?.text
                text != null && searchable(text).contains(needle)
            }?.let { InvoiceAddress(it, row.rowId) }
        })
    }

    /** NFC supports canonically equivalent Vietnamese without numeric conversion/accent removal. */
    private fun searchable(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)
        .lowercase(Locale.ROOT).map {
            // Match InvoiceMapping/domain text normalization for unsaved raw input too.
            if (it.isWhitespace() || Character.isSpaceChar(it) || it == '\u0085' || it in '\u001c'..'\u001f') ' ' else it
        }.joinToString("").trim().split(Regex(" +")).joinToString(" ")

    /** Wrap in display order; duplicate codes remain distinct stable row IDs. */
    fun next(matches: List<InvoiceAddress>, currentRow: String?, backwards: Boolean = false): InvoiceAddress? {
        if (matches.isEmpty()) return null
        val index = matches.indexOfFirst { it.rowId == currentRow }
        return if (index < 0) if (backwards) matches.last() else matches.first()
            else matches[(index + if (backwards) matches.size - 1 else 1) % matches.size]
    }
}
