package vn.edu.docintel.android.invoice

import java.util.Collections
import java.util.UUID
import vn.edu.docintel.android.text.withinCodePointLimit

/** RAM-only immutable edit value. No transport/normalization and no mutation of machine data. */
object InvoiceDraft {
    const val MAX_ROWS = 200
    const val MAX_VALUE_CODE_POINTS = 2048
    fun initial(base: InvoiceSnapshot): InvoiceEdits = freeze(base.edits ?: InvoiceEdits(emptyMap(),
        base.rows.map { InvoiceEditedRow(it.rowId, emptyMap()) }))

    private fun freeze(value: InvoiceEdits) = InvoiceEdits(
        Collections.unmodifiableMap(value.header.toMap()),
        Collections.unmodifiableList(value.rows.map { it.copy(cells = Collections.unmodifiableMap(it.cells.toMap())) }))

    fun change(value: InvoiceEdits, address: InvoiceAddress, edit: InvoiceEdit?): InvoiceEdits {
        require(edit?.reviewedValue?.withinCodePointLimit(MAX_VALUE_CODE_POINTS) != false)
        fun cells(old: Map<String, InvoiceEdit>): Map<String, InvoiceEdit> = old.toMutableMap().also {
            if (edit == null) it.remove(address.field) else it[address.field] = edit
        }
        return freeze(if (address.rowId == null) {
            require(address.field in InvoiceMapping.HEADER)
            value.copy(header = cells(value.header))
        } else {
            require(address.field in InvoiceMapping.COLUMNS && value.rows.any { it.rowId == address.rowId })
            value.copy(rows = value.rows.map { if (it.rowId == address.rowId) it.copy(cells = cells(it.cells)) else it })
        })
    }

    fun add(value: InvoiceEdits, newId: () -> String = { UUID.randomUUID().toString().replace("-", "") }): InvoiceEdits {
        require(value.rows.size < MAX_ROWS)
        val id = newId()
        require(Regex("[0-9a-f]{32}").matches(id) && value.rows.none { it.rowId == id })
        return freeze(value.copy(rows = value.rows + InvoiceEditedRow(id, emptyMap())))
    }

    fun remove(value: InvoiceEdits, id: String): InvoiceEdits {
        require(value.rows.any { it.rowId == id })
        return freeze(value.copy(rows = value.rows.filterNot { it.rowId == id }))
    }
}
