package vn.edu.docintel.android.documents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.IOException
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.upload.ProductDocument

/** A blank backend is an unconfigured UI key; it may never bind a gateway. */
data class LibraryOwner(val revision: Long, val backend: String) {
    init { require(revision >= 0) }
    val configured get() = backend.isNotBlank()
    override fun toString() = "LibraryOwner[identity redacted]"
}
enum class LibraryPhase { EMPTY, LOADING, READY, ERROR, PAUSED }
enum class LibraryIssue { AUTHENTICATION, CONNECTION_OR_CONTRACT, TIMEOUT, NOT_FOUND, NAVIGATION_BLOCKED, LIST_CHANGED }
private class LibraryListChangedException : IOException("Document list changed during bounded refresh")
data class LibraryUiState(
    val phase: LibraryPhase = LibraryPhase.EMPTY,
    val request: PageRequest = PageRequest(),
    val page: LibraryPage? = null,
    val issue: LibraryIssue? = null,
    val selected: ProductDocument? = null,
    val opening: Boolean = false,
) {
    override fun toString() = "LibraryUiState[phase=$phase,content redacted]"
}

/** One in-memory owner/backend context. All transitions issue GETs only. */
class LibraryViewModel(private val pageSize: Int = 10, private val timeoutMillis: Long = 15_000) : ViewModel() {
    init { require(pageSize in 1..100 && timeoutMillis > 0) }
    var state by mutableStateOf(LibraryUiState(request = PageRequest(pageSize)))
        private set
    private data class Binding(val owner: LibraryOwner, val gateway: LibraryGateway)
    private var binding: Binding? = null
    private var epoch = 0L
    private var job: Job? = null
    private var detailJob: Job? = null
    private var detailEpoch = 0L
    fun isBoundTo(owner: LibraryOwner) = owner.configured && binding?.owner == owner

    fun bind(owner: LibraryOwner, gateway: LibraryGateway) {
        if (!owner.configured) { clear(); return }
        if (binding?.owner == owner && state.phase != LibraryPhase.PAUSED) return
        val request = if (binding?.owner == owner) state.request else PageRequest(pageSize)
        val selected = if (binding?.owner == owner) state.selected else null
        clear()
        binding = Binding(owner, gateway)
        state = state.copy(selected = selected)
        load(request)
    }

    fun changeFilters(filters: DocumentFilters) {
        if (binding == null || state.opening || state.phase == LibraryPhase.PAUSED || state.request.filters == filters) return
        load(state.request.withFilters(filters))
    }

    fun clearFilters() = changeFilters(DocumentFilters())

    fun refresh() { if (!state.opening && state.phase != LibraryPhase.LOADING && state.phase != LibraryPhase.PAUSED) load(state.request) }
    fun next() { if (!state.opening && state.phase == LibraryPhase.READY) state.page?.next?.let(::load) }
    fun previous() { if (!state.opening && state.phase == LibraryPhase.READY) state.page?.previous?.let(::load) }

    private fun load(request: PageRequest) {
        val capture = binding ?: return
        val generation = ++epoch
        job?.cancel()
        state = state.copy(phase = LibraryPhase.LOADING, request = request, page = null, issue = null)
        job = viewModelScope.launch {
            try {
                withTimeout(timeoutMillis) {
                    capture.gateway.verify()
                    var actual = request
                    var page = capture.gateway.page(actual)
                    coroutineContext.ensureActive(); capture.gateway.verify()
                    libraryCheck(page.request == actual)
                    if (page.items.isEmpty() && actual.offset > 0 && actual.offset >= page.total) {
                        val offset = if (page.total == 0) 0 else ((page.total - 1) / actual.limit) * actual.limit
                        actual = actual.copy(offset = offset)
                        page = capture.gateway.page(actual)
                        coroutineContext.ensureActive(); capture.gateway.verify()
                        libraryCheck(page.request == actual)
                    }
                    if (page.items.isEmpty() && (page.total > actual.offset || actual.offset > 0)) throw LibraryListChangedException()
                    if (binding === capture && epoch == generation) state = state.copy(phase = LibraryPhase.READY, request = actual, page = page, issue = null)
                }
            } catch (_: TimeoutCancellationException) { failure(capture, generation, LibraryIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                val issue = when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> LibraryIssue.AUTHENTICATION
                    is LibraryListChangedException -> LibraryIssue.LIST_CHANGED
                    else -> LibraryIssue.CONNECTION_OR_CONTRACT
                }
                failure(capture, generation, issue)
            }
        }
    }

    private fun failure(capture: Binding, generation: Long, issue: LibraryIssue) {
        if (binding !== capture || epoch != generation) return
        val request = state.request
        if (issue == LibraryIssue.AUTHENTICATION) { clear(); state = LibraryUiState(LibraryPhase.ERROR, request, issue = issue) }
        else state = state.copy(phase = LibraryPhase.ERROR,
            request = if (issue == LibraryIssue.LIST_CHANGED) request.copy(offset = 0) else request,
            page = null, issue = issue)
    }

    /** Recheck the navigation guard after GET: a late response must not discard newly entered edits. */
    fun open(summary: LibrarySummary, mayNavigate: () -> Boolean = { true }) {
        if (state.phase != LibraryPhase.READY || state.opening) return
        if (state.page?.items?.none { it == summary } != false) return
        beginOpen(summary, mayNavigate)
    }

    fun reloadSelected(mayNavigate: () -> Boolean = { true }) {
        if (state.phase != LibraryPhase.READY || state.opening) return
        val document = state.selected ?: return
        val summary = try { LibrarySummary.fromWire(document.payload) }
        catch (_: IOException) { state = state.copy(issue = LibraryIssue.CONNECTION_OR_CONTRACT); return }
        beginOpen(summary, mayNavigate)
    }

    private fun beginOpen(summary: LibrarySummary, mayNavigate: () -> Boolean) {
        if (!mayNavigate()) { state = state.copy(issue = LibraryIssue.NAVIGATION_BLOCKED); return }
        val capture = binding ?: return
        val generation = ++detailEpoch
        detailJob?.cancel()
        state = state.copy(opening = true, issue = null)
        detailJob = viewModelScope.launch {
            try {
                withTimeout(timeoutMillis) {
                    capture.gateway.verify()
                    val detail = capture.gateway.document(summary)
                    coroutineContext.ensureActive(); capture.gateway.verify()
                    libraryCheck(detail.documentId == summary.documentId && detail.sha256 == summary.inputSha256 &&
                        detail.documentType == summary.documentType && detail.dataOrigin == summary.dataOrigin)
                    if (binding === capture && detailEpoch == generation) {
                        state = if (mayNavigate()) state.copy(selected = detail, opening = false, issue = null)
                            else state.copy(opening = false, issue = LibraryIssue.NAVIGATION_BLOCKED)
                    }
                }
            } catch (_: TimeoutCancellationException) { detailFailure(capture, generation, LibraryIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                val issue = when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> LibraryIssue.AUTHENTICATION
                    is ReviewHttpException -> if (failure.status == 404) LibraryIssue.NOT_FOUND else LibraryIssue.CONNECTION_OR_CONTRACT
                    else -> LibraryIssue.CONNECTION_OR_CONTRACT
                }
                detailFailure(capture, generation, issue)
            }
        }
    }

    fun closeSelected(mayNavigate: () -> Boolean = { true }) {
        if (state.opening) return
        if (!mayNavigate()) { state = state.copy(issue = LibraryIssue.NAVIGATION_BLOCKED); return }
        detailEpoch++; detailJob?.cancel(); detailJob = null
        state = state.copy(selected = null, issue = null)
    }

    private fun detailFailure(capture: Binding, generation: Long, issue: LibraryIssue) {
        if (binding !== capture || detailEpoch != generation) return
        if (issue == LibraryIssue.AUTHENTICATION) { clear(); state = state.copy(issue = issue) }
        else state = state.copy(opening = false, issue = issue)
    }

    fun pause() {
        epoch++; detailEpoch++; job?.cancel(); detailJob?.cancel(); job = null; detailJob = null
        // The rendering coordinator hides this process-local target while paused. ReviewWorkspace
        // still needs its identity to preserve an unsaved draft/export ticket across Activity STOP.
        state = state.copy(phase = if (binding == null) LibraryPhase.EMPTY else LibraryPhase.PAUSED,
            page = null, opening = false, issue = null)
    }
    fun clear() {
        epoch++; detailEpoch++; job?.cancel(); detailJob?.cancel(); job = null; detailJob = null; binding = null
        state = LibraryUiState(request = PageRequest(pageSize))
    }
    override fun onCleared() { clear(); super.onCleared() }
}
