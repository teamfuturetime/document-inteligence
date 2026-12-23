package vn.edu.docintel.android.review

import vn.edu.docintel.android.text.withinCodePointLimit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.docintel.client.SessionClient
import vn.edu.docintel.android.upload.DocumentValue

enum class ReviewActivity { IDLE, LOAD, SAVE, COMPARE, CONFIRM, EXPORT }
enum class ReviewIssue { CONNECTION, CONFLICT, UNKNOWN_WRITE, REJECTED, AUTHENTICATION, INVALID_EDIT, PAYLOAD_TOO_LARGE, EXPORT_CHANGED }
enum class ReviewNotice { LOADED, SAVED, CONFIRMED, COMPARED, EXPORTED, RUN_UPDATED }

data class ReviewUiState(
    val snapshot: ReviewSnapshot? = null,
    val draft: Map<String, ReviewDecision> = emptyMap(),
    val invoiceDraft: vn.edu.docintel.android.invoice.InvoiceEdits? = null,
    val comparison: ReviewComparison? = null,
    val activity: ReviewActivity = ReviewActivity.IDLE,
    val accessVerified: Boolean = false,
    val needsComparison: Boolean = false,
    val issue: ReviewIssue? = null,
    val notice: ReviewNotice? = null,
    val exported: ExportMetadata? = null,
    val exportFailure: ExportFailure? = null,
    val invoiceInputError: vn.edu.docintel.android.invoice.InvoiceAddress? = null,
) {
    val busy get() = activity != ReviewActivity.IDLE
    val dirty get() = draft.isNotEmpty() || invoiceDraft != null
    val canEditInvoice get() = snapshot?.invoice != null && !snapshot.historical && accessVerified && !busy && !needsComparison
    val canEdit get() = snapshot != null && snapshot.supportsLegacyActions && accessVerified && !busy && !needsComparison
    private val canWriteInvoice get() = canEditInvoice && snapshot?.let(InvoiceReviewRequests::supports) == true
    val canSave get() = (canEdit || canWriteInvoice) && dirty
    val canConfirm get() = (canEdit || canWriteInvoice) && !dirty && snapshot?.valid == true && !snapshot.confirmed
    val canExport get() = accessVerified && !busy && !needsComparison && !dirty && snapshot?.let(ExportSnapshot::eligible) == true
    override fun toString() = "ReviewUiState[activity=$activity,content redacted]"
}

class ReviewContextException : IOException("Review context is no longer current")

/** One owner/document context in memory. No write is triggered by bind, reload or recovery. */
class ReviewViewModel(private val timeoutMillis: Long = 15_000) : ViewModel() {
    init { require(timeoutMillis > 0) }
    var state by mutableStateOf(ReviewUiState())
        private set
    private data class Binding(val key: String, val target: ReviewTarget, val port: ReviewGateway)
    @Volatile private var binding: Binding? = null
    @Volatile private var epoch = 0L
    @Volatile private var verified = false
    private var job: Job? = null
    private var exportFailureContext: String? = null
    fun exportFailureFor(key: String): ExportFailure? = state.exportFailure.takeIf { exportFailureContext == key }
    private data class ExportTicket(val id: String, val binding: Binding, val base: ReviewSnapshot, var destination: ExportDestination? = null)
    private val exportChooser = ExportChooser()
    val exportRequest: ExportRequest? get() = exportChooser.pending
    var exportLaunchId by mutableStateOf<String?>(null)
        private set
    private var exportTicket by mutableStateOf<ExportTicket?>(null)
    val hasPendingExport: Boolean get() = exportTicket != null
    private class RowUndo(val binding: Any?, val snapshot: ReviewSnapshot,
        val deleted: vn.edu.docintel.android.invoice.InvoiceDraft.DeletedRow)
    private var rowUndo by mutableStateOf<RowUndo?>(null)
    var invoiceUndoFull by mutableStateOf(false)
        private set
    val canUndoInvoiceRow get() = rowUndo?.let { it.binding === binding && it.snapshot === state.snapshot &&
        state.canEditInvoice && !hasPendingExport } == true
    fun invoiceUndoAction(): () -> Unit {
        val ticket = rowUndo
        val allowed = invoiceSearchGuard()
        return action@{
            if (ticket == null || rowUndo !== ticket || !allowed() || !canUndoInvoiceRow) return@action
            val original = state.snapshot!!.invoice!!
            val current = state.invoiceDraft ?: vn.edu.docintel.android.invoice.InvoiceDraft.initial(original)
            if (current.rows.size >= vn.edu.docintel.android.invoice.InvoiceDraft.MAX_ROWS) {
                invoiceUndoFull = true; return@action
            }
            mutateInvoice { vn.edu.docintel.android.invoice.InvoiceDraft.restore(it, ticket.deleted) }
            rowUndo = null; invoiceUndoFull = false
        }
    }
    private fun clearRowUndo() { rowUndo = null; invoiceUndoFull = false }

    /** RAM-only UI reset marker, including explicit discard when the snapshot stays unchanged. */
    var invoiceSearchGeneration by mutableStateOf(0L)
        private set

    fun invoiceSearchGuard(): () -> Boolean {
        val owner = binding
        val snapshot = state.snapshot
        val draft = state.invoiceDraft
        val request = epoch
        val generation = invoiceSearchGeneration
        return { owner != null && binding === owner && epoch == request && verified &&
            state.accessVerified && !state.busy && state.snapshot === snapshot &&
            state.invoiceDraft === draft && invoiceSearchGeneration == generation }
    }

    /** A queued viewport action must not outlive the exact draft/session operation it came from. */
    fun invoiceCellNavigationGuard(): () -> Boolean {
        val current = invoiceSearchGuard()
        return { current() && state.canEditInvoice && !hasPendingExport }
    }

    fun isBoundTo(key: String) = binding?.key == key

    fun bind(key: String, target: ReviewTarget, port: ReviewGateway) {
        if (binding?.key != key || binding?.target != target) {
            clear()
            binding = Binding(key, target, port); verified = true
            state = ReviewUiState(accessVerified = true)
            reload()
        } else if (!verified) {
            verified = true; state = state.copy(accessVerified = true)
            reload()
        }
    }

    fun pause() {
        if (binding == null) return
        val uncertain = state.activity in setOf(ReviewActivity.SAVE, ReviewActivity.CONFIRM)
        if (state.activity == ReviewActivity.EXPORT) exportTicket = null
        epoch++; job?.cancel(); verified = false
        state = state.copy(activity = ReviewActivity.IDLE, accessVerified = false,
            needsComparison = state.needsComparison || uncertain,
            issue = if (uncertain) ReviewIssue.UNKNOWN_WRITE else state.issue)
    }

    fun clear() {
        clearRowUndo()
        exportFailureContext = null
        invoiceSearchGeneration++
        epoch++; job?.cancel(); binding = null; verified = false
        exportTicket = null
        exportLaunchId = null
        exportChooser.invalidate()
        state = ReviewUiState()
    }

    private fun current(capture: Binding, request: Long) {
        if (!verified || binding !== capture || epoch != request) throw ReviewContextException()
        capture.port.verify()
    }

    private fun validate(capture: Binding, snapshot: ReviewSnapshot) {
        checkWire(snapshot.target.documentId == capture.target.documentId && snapshot.target.inputSha256 == capture.target.inputSha256 && snapshot.target.documentType == capture.target.documentType)
    }

    private fun run(activity: ReviewActivity, exportPhase: (() -> ExportPhase)? = null, action: suspend (Binding, Long) -> Unit) {
        val capture = binding ?: return
        if (!verified) return
        job?.cancel(); val request = ++epoch
        exportFailureContext = null
        state = state.copy(activity = activity, issue = null, notice = null, exportFailure = null)
        job = viewModelScope.launch {
            try {
                withTimeout(timeoutMillis) { current(capture, request); action(capture, request) }
            } catch (cancelled: TimeoutCancellationException) { fail(capture, request, activity, cancelled, exportPhase?.invoke())
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (failure: Exception) { fail(capture, request, activity, failure, exportPhase?.invoke()) }
        }
    }

    private fun fail(capture: Binding, request: Long, activity: ReviewActivity, failure: Exception, exportPhase: ExportPhase? = null) {
        if (epoch != request || binding !== capture || !verified) return
        val exportFailure = exportPhase?.let { ExportFailure.at(it, failure) }
        exportFailureContext = capture.key.takeIf { exportFailure != null }
        if (failure is SessionClient.StaleSessionException || failure is SessionClient.StatusException || failure is ReviewContextException) {
            clear()
            exportFailureContext = capture.key.takeIf { exportFailure != null }
            state = ReviewUiState(issue = ReviewIssue.AUTHENTICATION, exportFailure = exportFailure); return
        }
        val write = activity in setOf(ReviewActivity.SAVE, ReviewActivity.CONFIRM)
        val rejected = failure is ReviewHttpException && failure.status in setOf(400, 403, 404, 413, 422)
        state = state.copy(activity = ReviewActivity.IDLE, exportFailure = exportFailure,
            exported = if (exportPhase != null) null else state.exported, notice = null,
            needsComparison = state.needsComparison || write && !rejected || activity == ReviewActivity.LOAD && state.snapshot != null,
            issue = when {
                failure is IllegalArgumentException -> ReviewIssue.INVALID_EDIT
                rejected -> ReviewIssue.REJECTED
                write -> ReviewIssue.UNKNOWN_WRITE
                else -> ReviewIssue.CONNECTION
            })
    }

    fun reload() {
        if (state.busy || state.snapshot?.invoice != null && state.dirty && !state.needsComparison) return
        clearRowUndo()
        run(ReviewActivity.LOAD) { capture, request ->
            val fresh = capture.port.load(); validate(capture, fresh); current(capture, request)
            val original = state.snapshot
            val changed = original != null && (fresh.target != original.target || fresh.revision != original.revision || fresh.status != original.status || fresh.decisions != original.decisions || fresh.effective != original.effective || fresh.invoice != original.invoice)
            // Preserve R273-01 for clean read-only refreshes. Uncertain writes and
            // drafts require an explicit comparison decision, even when GET agrees.
            val acceptReadOnly = original?.invoice != null && !state.dirty && !state.needsComparison
            state = if (acceptReadOnly) state.copy(
                snapshot = fresh, activity = ReviewActivity.IDLE, comparison = null,
                needsComparison = false, issue = null, exported = null, exportFailure = null,
                notice = if (fresh.target.runId != original?.target?.runId) ReviewNotice.RUN_UPDATED else ReviewNotice.LOADED,
            ) else if (original != null && (changed || state.needsComparison)) state.copy(
                activity = ReviewActivity.IDLE, comparison = ReviewComparison(original, fresh, state.draft.toMap(), state.invoiceDraft),
                needsComparison = true, issue = ReviewIssue.CONFLICT,
            ) else state.copy(snapshot = fresh, activity = ReviewActivity.IDLE, issue = null,
                notice = if (fresh.target.runId != capture.target.runId) ReviewNotice.RUN_UPDATED else ReviewNotice.LOADED)
            resumeExport()
        }
    }

    fun invoiceEditGuard(): () -> Boolean {
        val owner = binding
        val snapshot = state.snapshot
        return { binding === owner && state.snapshot === snapshot && state.canEditInvoice }
    }

    /** Invoice raw input stays separate from machine and persisted values. */
    fun editInvoiceFlat(fieldId: String, text: String?) {
        if (!state.canEditInvoice) return
        if (text != null && !text.withinCodePointLimit(vn.edu.docintel.android.invoice.InvoiceDraft.MAX_VALUE_CODE_POINTS)) {
            state=state.copy(issue=ReviewIssue.INVALID_EDIT, invoiceInputError=vn.edu.docintel.android.invoice.InvoiceAddress(fieldId));return
        }
        change(fieldId, ReviewDecision(true, text?.let { DocumentValue.Text(it) } ?: DocumentValue.Missing), true)
    }
    fun restoreInvoiceFlat(fieldId: String) {
        if(state.canEditInvoice) change(fieldId, ReviewDecision(false, DocumentValue.Missing), true)
    }
    fun editInvoice(address: vn.edu.docintel.android.invoice.InvoiceAddress, value: String?) =
        mutateInvoice(address) { vn.edu.docintel.android.invoice.InvoiceDraft.change(it, address, vn.edu.docintel.android.invoice.InvoiceEdit(value)) }
    fun restoreInvoice(address: vn.edu.docintel.android.invoice.InvoiceAddress) =
        mutateInvoice(address) { vn.edu.docintel.android.invoice.InvoiceDraft.change(it, address, null) }
    fun addInvoiceRow() = mutateInvoice { vn.edu.docintel.android.invoice.InvoiceDraft.add(it) }
    fun removeInvoiceRow(id: String) {
        if (!state.canEditInvoice || hasPendingExport) return
        val snapshot = state.snapshot!!
        val current = state.invoiceDraft ?: vn.edu.docintel.android.invoice.InvoiceDraft.initial(snapshot.invoice!!)
        if (current.rows.none { it.rowId == id }) return
        val deleted = vn.edu.docintel.android.invoice.InvoiceDraft.deleted(current, id)
        mutateInvoice { vn.edu.docintel.android.invoice.InvoiceDraft.remove(it, id) }
        rowUndo = RowUndo(binding, snapshot, deleted); invoiceUndoFull = false
    }
    private fun mutateInvoice(address: vn.edu.docintel.android.invoice.InvoiceAddress? = null, change: (vn.edu.docintel.android.invoice.InvoiceEdits) -> vn.edu.docintel.android.invoice.InvoiceEdits) {
        if (!state.canEditInvoice) return
        val base = vn.edu.docintel.android.invoice.InvoiceDraft.initial(state.snapshot!!.invoice!!)
        try {
            val next = change(state.invoiceDraft ?: base)
            state = state.copy(invoiceDraft = next.takeUnless { it == base }, invoiceInputError = null, issue = null, exported = null, exportFailure = null)
        } catch (_: IllegalArgumentException) { state = state.copy(issue = ReviewIssue.INVALID_EDIT, invoiceInputError = address, exportFailure = null) }
    }

    fun edit(fieldId: String, text: String) {
        if (!state.canEdit) return
        val definition = state.snapshot!!.definitions.firstOrNull { it.id == fieldId } ?: return
        if (!text.withinCodePointLimit(16_000)) { state = state.copy(issue = ReviewIssue.INVALID_EDIT, exportFailure = null); return }
        change(fieldId, reviewText(definition, text))
    }
    fun delete(fieldId: String) { change(fieldId, ReviewDecision(true, DocumentValue.Missing)) }
    fun restoreMachine(fieldId: String) { change(fieldId, ReviewDecision(false, DocumentValue.Missing)) }
    private fun change(fieldId: String, decision: ReviewDecision, invoice: Boolean = false) {
        if ((!state.canEdit && !(invoice && state.canEditInvoice)) || state.snapshot!!.definitions.none { it.id == fieldId }) return
        val draft = state.draft.toMutableMap()
        if (state.snapshot!!.decisions[fieldId] == decision) draft.remove(fieldId) else draft[fieldId] = decision
        state = state.copy(draft = draft.toMap(), invoiceInputError = null, issue = null, notice = null, exported = null, exportFailure = null)
    }
    val canDiscardInvoice get() = verified && state.canEditInvoice && state.dirty && !hasPendingExport
    fun invoiceDiscardAction(): InvoiceDiscardAction? {
        if (!canDiscardInvoice) return null
        val owner = binding
        val before = state
        val request = epoch
        return InvoiceDiscardAction({ binding === owner && epoch == request && state === before && canDiscardInvoice }, ::discard)
    }
    fun discard() {
        if (state.busy || !verified) return
        if (state.snapshot?.invoice != null && (!state.canEditInvoice || hasPendingExport)) return
        clearRowUndo()
        invoiceSearchGeneration++
        state = state.copy(draft = emptyMap(), invoiceDraft = null, invoiceInputError = null,
            issue = state.issue.takeUnless { it in setOf(ReviewIssue.INVALID_EDIT, ReviewIssue.PAYLOAD_TOO_LARGE) }, exported = null, exportFailure = null, notice = null)
    }

    fun keepLocalAfterComparison(expected: ReviewComparison? = state.comparison) {
        val compare = expected ?: return
        if (state.comparison !== compare || state.busy || !verified || !compare.sameRun) return
        clearRowUndo()
        val local = if (compare.latest.invoice != null) compare.local.filter { compare.latest.decisions[it.key] != it.value }
            else compare.local.toMap()
        val invoice = compare.latest.invoice?.let { latest ->
            compare.localInvoice?.takeUnless { it == vn.edu.docintel.android.invoice.InvoiceDraft.initial(latest) }
        }
        state = state.copy(snapshot = compare.latest, draft = local, invoiceDraft = invoice, invoiceInputError = null, comparison = null,
            needsComparison = false, issue = null, notice = ReviewNotice.COMPARED, exported = null, exportFailure = null)
    }
    fun useServerAfterComparison(expected: ReviewComparison? = state.comparison) {
        val compare = expected ?: return
        if (state.comparison !== compare || state.busy || !verified) return
        clearRowUndo()
        state = state.copy(snapshot = compare.latest, draft = emptyMap(), invoiceDraft = null, invoiceInputError = null, comparison = null,
            needsComparison = false, issue = null, notice = ReviewNotice.COMPARED, exported = null, exportFailure = null)
    }

    private suspend fun conflict(capture: Binding, request: Long, base: ReviewSnapshot) {
        current(capture, request)
        state = state.copy(activity = ReviewActivity.COMPARE, needsComparison = true, issue = ReviewIssue.CONFLICT)
        try {
            val fresh = capture.port.load(); validate(capture, fresh); current(capture, request)
            state = state.copy(activity = ReviewActivity.IDLE, comparison = ReviewComparison(base, fresh, state.draft.toMap(), state.invoiceDraft))
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (failure: Exception) {
            current(capture, request)
            state = state.copy(activity = ReviewActivity.IDLE, comparison = null, issue = ReviewIssue.CONFLICT)
        }
    }

    fun save(reopenConfirmed: Boolean = false, expected: ReviewSnapshot? = state.snapshot) {
        val base = state.snapshot ?: return
        if (base !== expected || !state.canSave || base.confirmed && !reopenConfirmed) return
        val changed = state.draft.toMap()
        val invoiceEdits = state.invoiceDraft
        // Admission errors are known not to have reached the server. Keep the draft
        // editable instead of incorrectly entering unknown-write recovery.
        try {
            val body = if (base.invoice != null) InvoiceReviewRequests.save(base, changed, invoiceEdits)
                else ReviewRequests.save(base, changed)
            body.fill(0)
        } catch (_: ReviewPayloadTooLargeException) {
            state = state.copy(issue = ReviewIssue.PAYLOAD_TOO_LARGE, exportFailure = null)
            return
        } catch (_: IllegalArgumentException) {
            state = state.copy(issue = ReviewIssue.INVALID_EDIT, exportFailure = null)
            return
        }
        run(ReviewActivity.SAVE) { capture, request ->
            try {
                val saved = if (base.invoice != null) capture.port.saveInvoice(base, changed, invoiceEdits)
                    else capture.port.save(base, changed)
                validate(capture, saved); current(capture, request)
                if (base.invoice != null) InvoiceReviewAcknowledgement.saved(base, changed, invoiceEdits, saved)
                else checkWire(saved.target == base.target && saved.revision == base.revision + 1 && changed.all { saved.decisions[it.key] == it.value })
                clearRowUndo()
                state = state.copy(snapshot = saved, draft = emptyMap(), invoiceDraft = null, invoiceInputError = null, comparison = null, activity = ReviewActivity.IDLE,
                    needsComparison = false, issue = null, notice = ReviewNotice.SAVED, exported = null, exportFailure = null)
            } catch (failure: ReviewHttpException) { if (failure.status == 409) conflict(capture, request, base) else throw failure }
        }
    }

    fun confirm(expected: ReviewSnapshot? = state.snapshot) {
        val base = state.snapshot ?: return
        if (base !== expected || !state.canConfirm) return
        run(ReviewActivity.CONFIRM) { capture, request ->
            try {
                val confirmed = if (base.invoice != null) capture.port.confirmInvoice(base) else capture.port.confirm(base)
                validate(capture, confirmed); current(capture, request)
                if (base.invoice != null) InvoiceReviewAcknowledgement.confirmed(base, confirmed)
                else checkWire(confirmed.target == base.target && confirmed.revision == base.revision && confirmed.confirmed)
                state = state.copy(snapshot = confirmed, activity = ReviewActivity.IDLE, notice = ReviewNotice.CONFIRMED, exported = null, exportFailure = null)
            } catch (failure: ReviewHttpException) { if (failure.status == 409) conflict(capture, request, base) else throw failure }
        }
    }

    /** A system document chooser may pause the Activity. Only a process-local identity ticket survives it. */
    fun prepareExport(): String? {
        val capture = binding ?: return null
        val base = state.snapshot ?: return null
        if (!state.canExport || exportTicket != null) return null
        val filename = "document-${base.target.documentId}-r${base.revision}.json"
        val request = exportChooser.begin(filename) ?: return null
        exportTicket = ExportTicket(request.id, capture, base)
        state = state.copy(issue = null, notice = null, exported = null, exportFailure = null)
        return filename
    }

    fun markExportLaunched(id: String): Boolean {
        val ticket = exportTicket ?: return false
        if (ticket.id != id) return false
        // A recreated host must not invalidate an already open chooser just
        // because the app is correctly paused/unverified behind that chooser.
        if (exportChooser.pending?.let { it.id == id && it.launched } == true) return false
        if (!state.canExport || binding !== ticket.binding) {
            exportChooser.consume(id); exportTicket = null
            return false
        }
        return exportChooser.launch(id)
    }

    /** The host launches DocumentsUI only for this explicit UI action, never on bind/reload. */
    fun requestExport() {
        if (prepareExport() != null) exportLaunchId = exportRequest?.id
    }

    fun exportLaunchFailed(id: String) {
        if (!exportChooser.consume(id)) return
        exportLaunchId = null
        if (exportTicket?.id != id) return
        exportTicket = null
        exportFailureContext = binding?.key
        state = state.copy(issue = ReviewIssue.REJECTED, notice = null, exported = null,
            exportFailure = ExportFailure(ExportPhase.CHOOSER, ExportFailureReason.LAUNCH, false))
    }

    /** Result delivery can precede ON_RESUME even if the Activity never reached ON_STOP.
     * Keep the destination pending until the RESUMED coordinator verifies owner and revision.
     */
    fun acceptExportResult(id: String, destination: ExportDestination?, revalidateOwner: () -> Unit) {
        if (!exportChooser.consume(id)) return
        exportLaunchId = null
        if (exportTicket?.id != id) return
        if (destination == null) { exportTicket = null; return }
        pause()
        revalidateOwner()
        exportTo(destination)
    }

    fun exportTo(destination: ExportDestination?) {
        val ticket = exportTicket ?: return
        exportChooser.consume(ticket.id)
        exportLaunchId = null
        if (destination == null) { exportTicket = null; return }
        ticket.destination = destination
        resumeExport()
    }

    private fun resumeExport() {
        val ticket = exportTicket ?: return
        val destination = ticket.destination ?: return
        if (!verified || state.busy) return
        val base = state.snapshot
        if (binding !== ticket.binding || !state.canExport || base != ticket.base) {
            exportTicket = null
            exportFailureContext = ticket.binding.key
            state = state.copy(issue = ReviewIssue.EXPORT_CHANGED, notice = null, exported = null,
                exportFailure = ExportFailure(ExportPhase.DOWNLOAD, ExportFailureReason.SNAPSHOT, true))
            return
        }
        exportTicket = null
        var phase = ExportPhase.DOWNLOAD
        run(ReviewActivity.EXPORT, exportPhase = { phase }) { capture, request ->
            try {
                val bytes = capture.port.export(ticket.base)
                try {
                    current(capture, request)
                    if (bytes.isEmpty() || bytes.size > ReviewJson.MAX_RESPONSE_BYTES) throw ReviewContractException()
                    phase = ExportPhase.DESTINATION
                    destination.write(bytes) { current(capture, request) }
                    phase = ExportPhase.POST_WRITE_VERIFY
                    current(capture, request)
                    // SAF and the backend cannot form one atomic transaction. Do not
                    // announce current-snapshot success if it changed during writing.
                    val fresh = capture.port.load()
                    validate(capture, fresh); current(capture, request)
                    ExportSnapshot.requireSame(ticket.base, fresh)
                    val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                    state = state.copy(activity = ReviewActivity.IDLE, notice = ReviewNotice.EXPORTED,
                        exported = ExportMetadata(ticket.base.target, ticket.base.revision, bytes.size, digest))
                } finally { bytes.fill(0) }
            } catch (failure: ReviewHttpException) {
                if (failure.status == 409) {
                    conflict(capture, request, ticket.base)
                    current(capture, request)
                    exportFailureContext = capture.key
                    state = state.copy(exportFailure = ExportFailure.at(phase, failure), exported = null, notice = null)
                } else throw failure
            }
        }
    }

    override fun onCleared() { clear(); super.onCleared() }
}
