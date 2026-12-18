package vn.edu.docintel.android.reprocess

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.docintel.client.SessionClient
import vn.edu.docintel.android.documents.LibraryOwner
import vn.edu.docintel.android.review.ReviewHttpException
import vn.edu.docintel.android.upload.ProductDocument

enum class ReprocessPhase { IDLE, PREPARING, CONFIRMING, SUBMITTING, POLLING, SUCCEEDED, FAILED, UNAVAILABLE, COMPARISON, RECOVERY_REQUIRED, ERROR }
enum class ReprocessIssue { NAVIGATION_BLOCKED, NOT_READY, CONNECTION, AUTHENTICATION, REJECTED, UNKNOWN_ACK, CONFLICT, TIMEOUT, CANCELED }
data class ReprocessUiState(val source: ReprocessTarget? = null, val phase: ReprocessPhase = ReprocessPhase.IDLE,
    val result: ProductDocument? = null, val comparison: ProductDocument? = null,
    val ticket: ReprocessTicket? = null, val issue: ReprocessIssue? = null) {
    val busy get() = phase in setOf(ReprocessPhase.PREPARING, ReprocessPhase.SUBMITTING, ReprocessPhase.POLLING)
    val locksContext get() = busy || phase in setOf(ReprocessPhase.CONFIRMING, ReprocessPhase.COMPARISON, ReprocessPhase.RECOVERY_REQUIRED)
    override fun toString() = "ReprocessUiState[phase=$phase,content redacted]"
}

/** One selected document/owner context. Preparation cannot send POST. */
class ReprocessViewModel(private val prepareTimeoutMillis: Long = 15_000,
    private val deadlineMillis: Long = 120_000, private val pollIntervalMillis: Long = 1_000) : ViewModel() {
    init { require(prepareTimeoutMillis > 0 && deadlineMillis > 0 && pollIntervalMillis > 0) }
    var state by mutableStateOf(ReprocessUiState())
        private set
    private data class Binding(val owner: LibraryOwner, val document: ProductDocument, val gateway: ReprocessGateway) {
        val target = ReprocessTarget.fromDocument(document)
    }
    private var binding: Binding? = null
    private var epoch = 0L
    private var job: Job? = null
    fun isBoundTo(owner: LibraryOwner, source: ReprocessTarget) = binding?.let { it.owner == owner && it.target == source } == true
    fun bind(owner: LibraryOwner, document: ProductDocument, gateway: ReprocessGateway) {
        val target = ReprocessTarget.fromDocument(document)
        if (isBoundTo(owner, target)) return
        clear(); binding = Binding(owner, document, gateway); state = ReprocessUiState(target)
    }
    fun prepare(mayProceed: () -> Boolean = { true }) {
        val capture = binding ?: return
        if (state.locksContext) return
        if (!mayProceed()) { state = state.copy(issue = ReprocessIssue.NAVIGATION_BLOCKED); return }
        val displayed = state.result ?: capture.document
        val generation = ++epoch
        job?.cancel(); state = state.copy(phase = ReprocessPhase.PREPARING, ticket = null, comparison = null, issue = null)
        job = viewModelScope.launch {
            try {
                val latest = withTimeout(prepareTimeoutMillis) {
                    capture.gateway.verify()
                    capture.gateway.prepare(ReprocessTarget.fromDocument(displayed)).also {
                        coroutineContext.ensureActive(); capture.gateway.verify(); capture.target.verifyIdentity(it)
                    }
                }
                if (binding !== capture || epoch != generation) return@launch
                state = when {
                    !mayProceed() -> state.copy(phase = ReprocessPhase.IDLE, issue = ReprocessIssue.NAVIGATION_BLOCKED)
                    latest.runId != displayed.runId || !latest.terminal -> state.copy(phase = ReprocessPhase.COMPARISON,
                        comparison = latest, issue = ReprocessIssue.CONFLICT)
                    else -> state.copy(phase = ReprocessPhase.CONFIRMING, ticket = ReprocessTicket.fromLatest(latest))
                }
            } catch (_: TimeoutCancellationException) { preparationFailure(capture, generation, ReprocessIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                preparationFailure(capture, generation, when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> ReprocessIssue.AUTHENTICATION
                    is ReprocessNotReadyException -> ReprocessIssue.NOT_READY
                    is ReviewHttpException -> ReprocessIssue.REJECTED
                    else -> ReprocessIssue.CONNECTION
                })
            }
        }
    }
    fun dismissConfirmation() { if (state.phase == ReprocessPhase.CONFIRMING) state = state.copy(phase = ReprocessPhase.IDLE, ticket = null) }
    private fun preparationFailure(capture: Binding, generation: Long, issue: ReprocessIssue) {
        if (binding !== capture || epoch != generation) return
        if (issue == ReprocessIssue.AUTHENTICATION) { clear(); state = ReprocessUiState(issue = issue) }
        else state = state.copy(phase = ReprocessPhase.ERROR, ticket = null, issue = issue)
    }
    fun clear() { epoch++; job?.cancel(); job = null; binding = null; state = ReprocessUiState() }
    override fun onCleared() { clear(); super.onCleared() }
}
