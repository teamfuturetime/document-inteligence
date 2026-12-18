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
import org.docintel.client.SessionClient

/** UI revision is a context key; requests still verify the real session lease. */
data class LibraryOwner(val revision: Long, val backend: String) {
    init { require(revision >= 0 && backend.isNotBlank()) }
    override fun toString() = "LibraryOwner[identity redacted]"
}
enum class LibraryPhase { EMPTY, LOADING, READY, ERROR, PAUSED }
enum class LibraryIssue { AUTHENTICATION, CONNECTION_OR_CONTRACT, TIMEOUT, NOT_FOUND, NAVIGATION_BLOCKED }
data class LibraryUiState(
    val phase: LibraryPhase = LibraryPhase.EMPTY,
    val request: PageRequest = PageRequest(),
    val page: LibraryPage? = null,
    val issue: LibraryIssue? = null,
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
    fun isBoundTo(owner: LibraryOwner) = binding?.owner == owner

    fun bind(owner: LibraryOwner, gateway: LibraryGateway) {
        if (binding?.owner == owner && state.phase != LibraryPhase.PAUSED) return
        val request = if (binding?.owner == owner) state.request else PageRequest(pageSize)
        clear()
        binding = Binding(owner, gateway)
        load(request)
    }

    fun refresh() { if (state.phase != LibraryPhase.LOADING && state.phase != LibraryPhase.PAUSED) load(state.request) }
    fun next() { if (state.phase == LibraryPhase.READY) state.page?.next?.let(::load) }
    fun previous() { if (state.phase == LibraryPhase.READY) state.page?.previous?.let(::load) }

    private fun load(request: PageRequest) {
        val capture = binding ?: return
        val generation = ++epoch
        job?.cancel()
        state = LibraryUiState(LibraryPhase.LOADING, request)
        job = viewModelScope.launch {
            try {
                withTimeout(timeoutMillis) {
                    capture.gateway.verify()
                    val page = capture.gateway.page(request)
                    coroutineContext.ensureActive(); capture.gateway.verify()
                    libraryCheck(page.request == request)
                    if (binding === capture && epoch == generation) state = LibraryUiState(LibraryPhase.READY, request, page)
                }
            } catch (_: TimeoutCancellationException) { failure(capture, generation, LibraryIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                val issue = if (failure is SessionClient.StaleSessionException || failure is SessionClient.StatusException)
                    LibraryIssue.AUTHENTICATION else LibraryIssue.CONNECTION_OR_CONTRACT
                failure(capture, generation, issue)
            }
        }
    }

    private fun failure(capture: Binding, generation: Long, issue: LibraryIssue) {
        if (binding !== capture || epoch != generation) return
        val request = state.request
        if (issue == LibraryIssue.AUTHENTICATION) { clear(); state = LibraryUiState(LibraryPhase.ERROR, request, issue = issue) }
        else state = LibraryUiState(LibraryPhase.ERROR, request, issue = issue)
    }

    fun pause() {
        epoch++; job?.cancel(); job = null
        state = LibraryUiState(if (binding == null) LibraryPhase.EMPTY else LibraryPhase.PAUSED, state.request)
    }
    fun clear() {
        epoch++; job?.cancel(); job = null; binding = null
        state = LibraryUiState(request = PageRequest(pageSize))
    }
    override fun onCleared() { clear(); super.onCleared() }
}
