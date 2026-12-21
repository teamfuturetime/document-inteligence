package vn.edu.docintel.android.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.review.ReviewSnapshot
import vn.edu.docintel.android.upload.DocumentValue

@Composable
internal fun InvoiceDetailPanel(snapshot: ReviewSnapshot, activeField: String?, requestedField: String?,
    onHandled: (String) -> Unit, onSelected: (String) -> Unit, editor: vn.edu.docintel.android.review.ReviewViewModel? = null) {
    val original = snapshot.invoice ?: return
    val mayEdit = editor?.invoiceEditGuard() ?: { false }
    val rowViewport = key(snapshot.target) { androidx.compose.foundation.lazy.rememberLazyListState() }
    val edits = editor?.state?.invoiceDraft ?: InvoiceDraft.initial(original)
    val invoice = original.copy(rows = edits.rows.mapIndexed { index, row ->
        InvoiceRow(row.rowId, index + 1, original.rows.firstOrNull { it.rowId == row.rowId }?.values.orEmpty())
    })
    LaunchedEffect(requestedField, invoice.rows.map { it.rowId }) {
        val parts = requestedField?.split(":").orEmpty()
        if (parts.size == 3 && parts[0] == "invoice") {
            val index = invoice.rows.indexOfFirst { it.rowId == parts[1] }
            if (index >= 0) rowViewport.scrollToItem(index) else requestedField?.let(onHandled)
        }
    }
    Text(stringResource(R.string.invoice_v2_title), Modifier.semantics { heading() })
    Text(stringResource(if(editor == null || snapshot.historical) R.string.invoice_v2_readonly else R.string.invoice_editor_local))
    for ((title, fields) in listOf(R.string.invoice_v2_seller to invoiceSellerLabels,
        R.string.invoice_v2_buyer to invoiceBuyerLabels, R.string.invoice_v2_totals to invoiceTotalsLabels)) {
        Text(stringResource(title), Modifier.semantics { heading() })
        fields.forEach { (id, label) ->
            val cell = if (id in invoice.header) invoice.headerCell(id) else InvoiceDisplayCell(
                InvoiceAddress(id), null, snapshot.effective[id], null)
            InvoiceValueCard(cell, stringResource(label), activeField, requestedField, onHandled, onSelected,
                flatValue = if (id in invoice.header) null else snapshot.machine[id],
                selectionKey = if (id in invoice.header) cell.address.evidenceKey else id,
                editor = editor, edits = edits)
        }
    }
    Text(stringResource(R.string.invoice_v2_items), Modifier.semantics { heading() })
    if (editor != null) Button(onClick = { if(mayEdit()) editor.addInvoiceRow() }, enabled = editor.state.canEditInvoice && edits.rows.size < InvoiceDraft.MAX_ROWS, modifier = Modifier.testTag("invoice-add-row")) { Text(stringResource(R.string.invoice_add_row)) }
    if (invoice.rows.isEmpty()) Text(stringResource(R.string.invoice_v2_empty))
    else Column(Modifier.horizontalScroll(rememberScrollState()).testTag("invoice-v2-table")) {
        Row {
            Text("#", Modifier.width(80.dp))
            invoiceRowLabels.values.forEach { Text(stringResource(it), Modifier.width(220.dp).semantics { heading() }) }
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.width((80 + 220 * InvoiceMapping.COLUMNS.size).dp).height(520.dp).testTag("invoice-rows"), state = rowViewport) {
            items(invoice.rows.size, key = { invoice.rows[it].rowId }) { index ->
                val row = invoice.rows[index]
                HorizontalDivider()
                Row {
                    Column(Modifier.width(80.dp)) { Text(row.lineNo.toString()); if(editor != null) TextButton(onClick={if(mayEdit()) editor.removeInvoiceRow(row.rowId)}, enabled=editor.state.canEditInvoice, modifier=Modifier.testTag("invoice-remove-${row.rowId}")) { Text(stringResource(R.string.invoice_remove_row)) } }
                    invoice.rowCells(row).forEach { cell ->
                        InvoiceValueCard(cell, stringResource(R.string.invoice_v2_line, row.lineNo) + " · " +
                            stringResource(invoiceRowLabels.getValue(cell.address.field)), activeField, requestedField,
                            onHandled, onSelected, modifier = Modifier.width(220.dp), editor = editor, edits = edits)
                    }
                }
            }
        }
    }
    InvoiceValidationPanel(snapshot)
}

private val moneyFields = setOf("subtotal", "discount_amount", "tax_amount", "service_fee", "total_amount",
    "cash_received", "change_amount", "unit_price", "line_amount")

@Composable
private fun invoiceDisplay(value: DocumentValue?, field: String, deleted: Boolean = false): String = when (value) {
    null -> stringResource(R.string.invoice_v2_absent)
    DocumentValue.Missing -> stringResource(if (deleted) R.string.invoice_v2_deleted else R.string.invoice_v2_null)
    is DocumentValue.Integer -> if (field in moneyFields) stringResource(R.string.invoice_v2_vnd, value.number.toString()) else value.number.toString()
    is DocumentValue.Text -> when {
        value.text.isEmpty() -> stringResource(R.string.invoice_v2_blank)
        field == "tax_included" && value.text == "yes" -> stringResource(R.string.invoice_v2_tax_in)
        field == "tax_included" && value.text == "no" -> stringResource(R.string.invoice_v2_tax_out)
        else -> value.text
    }
}

@Composable
private fun InvoiceValueCard(cell: InvoiceDisplayCell, label: String, active: String?, requested: String?,
    onHandled: (String) -> Unit, onSelected: (String) -> Unit, modifier: Modifier = Modifier,
    flatValue: DocumentValue? = null, selectionKey: String = cell.address.evidenceKey, editor: vn.edu.docintel.android.review.ReviewViewModel? = null, edits: InvoiceEdits? = null) {
    val requester = remember { BringIntoViewRequester() }
    val editorFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(requested, selectionKey) {
        if (requested == selectionKey) { if(editor != null) editorFocus.requestFocus() else requester.bringIntoView(); onHandled(selectionKey) }
    }
    val machine = cell.machine?.normalizedValue ?: flatValue
    val effective = cell.effective.takeUnless { it == DocumentValue.Missing && machine == null && cell.edit == null }
    OutlinedCard(onClick = { onSelected(selectionKey) },
        modifier = modifier.padding(2.dp).bringIntoViewRequester(requester).testTag(selectionKey)) {
        Column(Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.invoice_v2_machine, invoiceDisplay(machine, cell.address.field)))
            Text(stringResource(R.string.invoice_v2_effective, invoiceDisplay(effective, cell.address.field, cell.edit != null)))
            if (editor == null && cell.edit != null) {
                val raw = cell.edit.reviewedValue?.let { if (it.isEmpty()) "\"\"" else it } ?: "null"
                Text(stringResource(R.string.invoice_revision_raw_server, raw))
            }
            if (editor != null && edits != null) {
                if (cell.address.rowId != null || cell.address.field in InvoiceMapping.HEADER)
                    InvoiceCellEditor(cell, label, edits, editor, editorFocus) { onSelected(selectionKey) }
                else InvoiceFlatCellEditor(cell.address.field, label, editor, editorFocus) { onSelected(selectionKey) }
            }
            if (active == selectionKey) Text(stringResource(R.string.invoice_v2_selected))
            if (cell.evidenceIds().isEmpty() && selectionKey.startsWith("invoice:")) Text(stringResource(R.string.invoice_v2_no_evidence))
        }
    }
}
