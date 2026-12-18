package vn.edu.docintel.android.history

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
import vn.edu.docintel.android.documents.LibraryOwner
import vn.edu.docintel.android.review.ReviewHttpException

enum class HistoryPhase { CLOSED, LOADING, READY, ERROR, PAUSED }
enum class HistoryIssue { AUTHENTICATION, NOT_FOUND, CONNECTION_OR_CONTRACT, TIMEOUT }
data class HistoryUiState(val target: HistoryTarget? = null, val open: Boolean = false,
    val phase: HistoryPhase = HistoryPhase.CLOSED, val snapshot: HistorySnapshot? = null, val issue: HistoryIssue? = null) {
    override fun toString() = "HistoryUiState[phase=$phase,content redacted]"
}

/** Owns only history metadata, never a ReviewViewModel or a write gateway. */
class HistoryViewModel(private val timeoutMillis: Long = 15_000) : ViewModel() {
    init { require(timeoutMillis > 0) }
    var state by mutableStateOf(HistoryUiState())
        private set
    private data class Binding(val owner: LibraryOwner, val target: HistoryTarget, val gateway: HistoryGateway)
    private var binding: Binding? = null
    private var epoch = 0L
    private var job: Job? = null
    fun isBoundTo(owner: LibraryOwner, target: HistoryTarget) = owner.configured && binding?.let { it.owner == owner && it.target == target } == true
    fun bind(owner: LibraryOwner, target: HistoryTarget, gateway: HistoryGateway) {
        if (!owner.configured) { clear(); return }
        val old = binding
        if (isBoundTo(owner, target) && state.phase != HistoryPhase.PAUSED) return
        val keepOpen = old?.owner == owner && state.open
        clear()
        binding = Binding(owner, target, gateway)
        state = HistoryUiState(target, open = keepOpen)
        if (keepOpen) load()
    }
    fun open() { if (binding != null && !state.open && state.phase != HistoryPhase.PAUSED) { state = state.copy(open = true); load() } }
    fun refresh() { if (state.open && state.phase !in setOf(HistoryPhase.LOADING, HistoryPhase.PAUSED)) load() }
    fun close() { epoch++; job?.cancel(); job = null; state = HistoryUiState(target = binding?.target) }
    private fun load() {
        val capture = binding ?: return
        val generation = ++epoch
        job?.cancel()
        state = HistoryUiState(capture.target, true, HistoryPhase.LOADING)
        job = viewModelScope.launch {
            try {
                val result = withTimeout(timeoutMillis) {
                    capture.gateway.verify()
                    capture.gateway.read(capture.target).also {
                        coroutineContext.ensureActive(); capture.gateway.verify(); historyCheck(it.target == capture.target)
                    }
                }
                if (binding === capture && epoch == generation) state = HistoryUiState(capture.target, true, HistoryPhase.READY, result)
            } catch (_: TimeoutCancellationException) { failure(capture, generation, HistoryIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                failure(capture, generation, when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> HistoryIssue.AUTHENTICATION
                    is ReviewHttpException -> if (failure.status == 404) HistoryIssue.NOT_FOUND else HistoryIssue.CONNECTION_OR_CONTRACT
                    else -> HistoryIssue.CONNECTION_OR_CONTRACT
                })
            }
        }
    }
    private fun failure(capture: Binding, generation: Long, issue: HistoryIssue) {
        if (binding !== capture || epoch != generation) return
        if (issue == HistoryIssue.AUTHENTICATION) { clear(); state = HistoryUiState(issue = issue) }
        else state = HistoryUiState(capture.target, true, HistoryPhase.ERROR, issue = issue)
    }
    fun pause() { epoch++; job?.cancel(); job = null; state = state.copy(phase = HistoryPhase.PAUSED, snapshot = null, issue = null) }
    fun clear() { epoch++; job?.cancel(); job = null; binding = null; state = HistoryUiState() }
    override fun onCleared() { clear(); super.onCleared() }
}
