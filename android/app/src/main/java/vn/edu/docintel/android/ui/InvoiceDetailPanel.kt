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
import androidx.compose.ui.semantics.liveRegion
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
    // Query/navigation stay in composition memory, never SavedState/disk. A discard
    // invalidates callbacks synchronously even before this key is recomposed.
    val searchGeneration = editor?.invoiceSearchGeneration
    val search = key(snapshot, searchGeneration) { remember { InvoiceSearchUi() } }
    val inputMemory = remember(snapshot, searchGeneration) { InvoiceInputMemory() }
    DisposableEffect(search) { onDispose { search.alive = false } }
    val maySearch = editor?.invoiceSearchGuard() ?: { search.alive }
    val mayNavigate = editor?.invoiceCellNavigationGuard() ?: { false }
    val matches = remember(original, edits, search.query) { InvoiceRowSearch.matches(original, edits, search.query) }
    val position = matches.indexOfFirst { it.rowId == search.activeRow } + 1
    val localRequest = search.pending
    val focusRequest = requestedField ?: localRequest?.address?.evidenceKey
    val requestToken = localRequest ?: requestedField
    var revealedRequest by remember(snapshot, searchGeneration) { mutableStateOf<Any?>(null) }
    val focusAllowed = if (requestedField != null) ({ true }) else ({
        search.alive && search.pending === localRequest && localRequest?.allowed?.invoke() == true
    })
    val handled: (String) -> Unit = { field ->
        if (requestedField == field) onHandled(field)
        else if (search.alive && search.pending === localRequest && localRequest?.address?.evidenceKey == field && localRequest.allowed()) {
            // A request to an already focused input has no onFocusChanged event.
            // Acknowledge the actual destination, not an assumed focus transition.
            search.cell = localRequest.address
            search.pending = null
        }
    }
    val invoice = original.copy(rows = edits.rows.mapIndexed { index, row ->
        InvoiceRow(row.rowId, index + 1, original.rows.firstOrNull { it.rowId == row.rowId }?.values.orEmpty())
    })
    val rowIds = invoice.rows.map { it.rowId }
    SideEffect {
        if (search.cell?.rowId !in rowIds) search.cell = null
        val tags = rowIds.flatMap { row -> InvoiceCellNavigation.columns.map { "edit-invoice:$row:$it" } }.toSet()
        inputMemory.retain(tags)
    }
    val chooseCell: (String) -> Unit = { field ->
        if (search.alive) {
            search.cell = invoice.rows.asSequence().flatMap { row ->
                InvoiceCellNavigation.columns.asSequence().map { InvoiceAddress(it, row.rowId) }
            }.firstOrNull { it.evidenceKey == field }
            onSelected(field)
        }
    }
    LaunchedEffect(focusRequest, requestToken, rowIds) {
        revealedRequest = null
        val parts = focusRequest?.split(":").orEmpty()
        if (parts.size == 3 && parts[0] == "invoice") {
            val index = invoice.rows.indexOfFirst { it.rowId == parts[1] }
            if (focusAllowed()) {
                if (index >= 0) {
                    rowViewport.scrollToItem(index)
                    if (focusAllowed()) revealedRequest = requestToken
                } else focusRequest?.let(handled)
            }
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
            InvoiceValueCard(cell, stringResource(label), activeField, requestedField, onHandled, chooseCell,
                flatValue = if (id in invoice.header) null else snapshot.machine[id],
                selectionKey = if (id in invoice.header) cell.address.evidenceKey else id,
                editor = editor, edits = edits)
        }
    }
    Text(stringResource(R.string.invoice_v2_items), Modifier.semantics { heading() })
    if (editor != null) {
        val undo = editor.invoiceUndoAction()
        TextButton(onClick = undo, enabled = editor.canUndoInvoiceRow,
            modifier = Modifier.testTag("invoice-undo-delete")) { Text(stringResource(R.string.invoice_undo_delete)) }
        Text(stringResource(R.string.invoice_undo_policy))
        if (editor.invoiceUndoFull) Text(stringResource(R.string.invoice_undo_full), color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
    }
    InvoiceRowSearchControls(search.query, matches.size, position, editor?.state?.busy != true,
        change = { text -> if (search.alive && maySearch()) {
            search.query = text; search.activeRow = null; search.pending = null
        } },
        clear = { if (search.alive && maySearch()) {
            search.query = ""; search.activeRow = null; search.pending = null; search.cell = null
        } },
        move = { backwards -> if (search.alive && maySearch()) {
            InvoiceRowSearch.next(matches, search.activeRow, backwards)?.let { address ->
                search.activeRow = address.rowId
                search.pending = InvoiceSearchFocus(address) { search.alive && maySearch() }
            }
        } })
    val canNavigate = editor?.state?.canEditInvoice == true && !editor.hasPendingExport
    // Removed rows never map to their previous numeric position. Undo does not resurrect a queued request.
    val currentCell = search.cell?.takeIf { it.rowId in rowIds }
    if (editor != null) InvoiceCellNavigationControls(rowIds,
        if (canNavigate) InvoiceCellNavigation.move(rowIds, currentCell, true) else null,
        if (canNavigate) InvoiceCellNavigation.move(rowIds, currentCell) else null,
        move = { address -> if (search.alive && mayNavigate() && address.rowId in rowIds) {
            currentCell?.let { inputMemory.leaving("edit-${it.evidenceKey}") }
            search.pending = InvoiceSearchFocus(address) { search.alive && mayNavigate() }
        } })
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
                            stringResource(invoiceRowLabels.getValue(cell.address.field)), activeField,
                            focusRequest.takeIf { revealedRequest === requestToken },
                            handled, chooseCell, modifier = Modifier.width(220.dp), editor = editor, edits = edits,
                requestAllowed = focusAllowed, requestToken = requestToken, inputMemory = inputMemory)
                    }
                }
            }
        }
    }
    InvoiceValidationPanel(snapshot)
}

private class InvoiceSearchUi {
    var query by mutableStateOf("")
    var activeRow by mutableStateOf<String?>(null)
    var pending by mutableStateOf<InvoiceSearchFocus?>(null)
    var alive = true
    var cell by mutableStateOf<InvoiceAddress?>(null)
}
private class InvoiceSearchFocus(val address: InvoiceAddress, val allowed: () -> Boolean)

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
    flatValue: DocumentValue? = null, selectionKey: String = cell.address.evidenceKey, editor: vn.edu.docintel.android.review.ReviewViewModel? = null, edits: InvoiceEdits? = null,
    requestAllowed: () -> Boolean = { true }, requestToken: Any? = requested, inputMemory: InvoiceInputMemory? = null) {
    val requester = remember { BringIntoViewRequester() }
    val editorFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(requested, selectionKey, requestToken) {
        if (requested == selectionKey && requestAllowed()) {
            // Reveal horizontally and in the enclosing review before focusing or opening the IME.
            requester.bringIntoView()
            if (requestAllowed()) {
                if (editor?.state?.canEditInvoice == true) {
                    if (!editorFocus.requestFocus(androidx.compose.ui.focus.FocusDirection.Enter)) return@LaunchedEffect
                    withFrameNanos { }
                    if (!requestAllowed()) return@LaunchedEffect
                    inputMemory?.restore("edit-$selectionKey")
                }
                if (requestAllowed()) onHandled(selectionKey)
            }
        }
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
                    InvoiceCellEditor(cell, label, edits, editor, editorFocus, inputMemory) { onSelected(selectionKey) }
                else InvoiceFlatCellEditor(cell.address.field, label, editor, editorFocus) { onSelected(selectionKey) }
            }
            if (active == selectionKey) Text(stringResource(R.string.invoice_v2_selected))
            if (cell.evidenceIds().isEmpty() && selectionKey.startsWith("invoice:")) Text(stringResource(R.string.invoice_v2_no_evidence))
        }
    }
}
