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
    private var attempted = false
    var paused by mutableStateOf(false)
        private set
    fun isBoundTo(owner: LibraryOwner, source: ReprocessTarget) = owner.configured && binding?.let { it.owner == owner && it.target == source } == true
    fun bind(owner: LibraryOwner, document: ProductDocument, gateway: ReprocessGateway) {
        if (!owner.configured) { clear(); return }
        val target = ReprocessTarget.fromDocument(document)
        val same = isBoundTo(owner, target)
        if (same && !paused) return
        if (same) {
            epoch++; job?.cancel(); job = null; binding = Binding(owner, document, gateway); paused = false
        } else {
            clear(); binding = Binding(owner, document, gateway); state = ReprocessUiState(target)
        }
    }
    fun prepare(mayProceed: () -> Boolean = { true }) {
        if (paused) return
        val capture = binding ?: return
        if (state.locksContext) return
        if (!mayProceed()) { state = state.copy(issue = ReprocessIssue.NAVIGATION_BLOCKED); return }
        val displayed = state.result ?: capture.document
        val generation = ++epoch
        attempted = false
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
    fun confirm(mayProceed: () -> Boolean = { true }) = confirmTicket(false, mayProceed)
    fun confirmGoogle(sendToGoogle: Boolean, mayProceed: () -> Boolean = { true }) {
        if (sendToGoogle) confirmTicket(true, mayProceed)
    }
    private fun confirmTicket(googleConsent: Boolean, mayProceed: () -> Boolean) {
        if (paused) return
        val capture = binding ?: return
        val pendingTicket = state.ticket ?: return
        if (state.phase != ReprocessPhase.CONFIRMING) return
        if (pendingTicket.requiresGoogleConsent && !googleConsent || !pendingTicket.requiresGoogleConsent && googleConsent) return
        val ticket = if (googleConsent) pendingTicket.consentingToGoogle() else pendingTicket
        if (!mayProceed()) { state = state.copy(phase = ReprocessPhase.IDLE, ticket = null, issue = ReprocessIssue.NAVIGATION_BLOCKED); return }
        val generation = ++epoch
        attempted = true
        job?.cancel(); state = state.copy(phase = ReprocessPhase.SUBMITTING, ticket = null, issue = null)
        job = viewModelScope.launch {
            var acknowledged = false
            try {
                withTimeout(deadlineMillis) {
                    capture.gateway.verify()
                    val accepted = capture.gateway.submit(ticket)
                    coroutineContext.ensureActive(); capture.gateway.verify(); capture.target.verifyIdentity(accepted)
                    if (accepted.runId == ticket.target.runId) throw java.io.IOException("Accepted run did not advance")
                    acknowledged = true
                    follow(capture, generation, accepted)
                }
            } catch (_: TimeoutCancellationException) { attemptFailure(capture, generation, ReprocessIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                if (binding !== capture || epoch != generation) return@launch
                val issue = when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> ReprocessIssue.AUTHENTICATION
                    is ReprocessNotReadyException -> ReprocessIssue.NOT_READY
                    is ReviewHttpException -> if (acknowledged) ReprocessIssue.CONNECTION else if (failure.status == 409) ReprocessIssue.CONFLICT
                        else if (failure.status in setOf(400, 403, 404, 422, 429, 503)) ReprocessIssue.REJECTED else ReprocessIssue.UNKNOWN_ACK
                    else -> if (acknowledged) ReprocessIssue.CONNECTION else ReprocessIssue.UNKNOWN_ACK
                }
                if (issue == ReprocessIssue.CONFLICT) {
                    state = state.copy(phase = ReprocessPhase.PREPARING, issue = issue)
                    readComparison(capture, generation, issue)
                } else attemptFailure(capture, generation, issue)
            }
        }
    }
    /** Explicit GET-only recovery; no path from uncertain ACK directly back to submit. */
    fun recover() {
        if (paused) return
        val capture = binding ?: return
        if (state.phase !in setOf(ReprocessPhase.RECOVERY_REQUIRED, ReprocessPhase.COMPARISON)) return
        val generation = ++epoch
        val reason = state.issue ?: ReprocessIssue.UNKNOWN_ACK
        job?.cancel(); state = state.copy(phase = ReprocessPhase.PREPARING, ticket = null)
        job = viewModelScope.launch { readComparison(capture, generation, reason) }
    }
    private suspend fun readComparison(capture: Binding, generation: Long, reason: ReprocessIssue) {
        try {
            val latest = withTimeout(prepareTimeoutMillis) {
                capture.gateway.verify()
                capture.gateway.latest(capture.target).also {
                    currentCoroutineContext().ensureActive(); capture.gateway.verify(); capture.target.verifyIdentity(it)
                }
            }
            if (binding === capture && epoch == generation) state = state.copy(phase = ReprocessPhase.COMPARISON,
                comparison = latest, ticket = null, issue = reason)
        } catch (_: TimeoutCancellationException) { attemptFailure(capture, generation, ReprocessIssue.TIMEOUT)
        } catch (canceled: CancellationException) { throw canceled
        } catch (failure: Exception) {
            attemptFailure(capture, generation, if (failure is SessionClient.StaleSessionException || failure is SessionClient.StatusException)
                ReprocessIssue.AUTHENTICATION else ReprocessIssue.CONNECTION)
        }
    }
    fun adoptLatest(mayProceed: () -> Boolean = { true }) {
        if (paused) return
        val capture = binding ?: return
        val latest = state.comparison ?: return
        if (state.phase != ReprocessPhase.COMPARISON) return
        if (!mayProceed()) { state = state.copy(issue = ReprocessIssue.NAVIGATION_BLOCKED); return }
        val generation = ++epoch
        job?.cancel()
        state = state.copy(phase = ReprocessPhase.POLLING, result = latest, comparison = null, ticket = null, issue = null)
        job = viewModelScope.launch {
            try { withTimeout(deadlineMillis) { follow(capture, generation, latest) }
            } catch (_: TimeoutCancellationException) { attemptFailure(capture, generation, ReprocessIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                attemptFailure(capture, generation, if (failure is SessionClient.StaleSessionException || failure is SessionClient.StatusException)
                    ReprocessIssue.AUTHENTICATION else ReprocessIssue.CONNECTION)
            }
        }
    }
    private suspend fun follow(capture: Binding, generation: Long, initial: ProductDocument) {
        var latest = initial
        val acceptedRun = initial.runId
        while (binding === capture && epoch == generation) {
            capture.target.verifyIdentity(latest)
            if (latest.runId != acceptedRun) {
                state = state.copy(phase = ReprocessPhase.COMPARISON, comparison = latest, issue = ReprocessIssue.CONFLICT)
                return
            }
            state = state.copy(phase = if (latest.terminal) when (latest.status) {
                "succeeded" -> ReprocessPhase.SUCCEEDED; "failed" -> ReprocessPhase.FAILED; else -> ReprocessPhase.UNAVAILABLE
            } else ReprocessPhase.POLLING, result = latest, ticket = null, comparison = null, issue = null)
            if (latest.terminal) return
            delay(pollIntervalMillis)
            latest = capture.gateway.latest(ReprocessTarget.fromDocument(latest))
            currentCoroutineContext().ensureActive(); capture.gateway.verify()
        }
    }
    private fun attemptFailure(capture: Binding, generation: Long, issue: ReprocessIssue) {
        if (binding !== capture || epoch != generation) return
        if (issue == ReprocessIssue.AUTHENTICATION) { clear(); state = ReprocessUiState(issue = issue) }
        else state = state.copy(phase = if (issue in setOf(ReprocessIssue.NOT_READY, ReprocessIssue.REJECTED)) ReprocessPhase.ERROR
            else ReprocessPhase.RECOVERY_REQUIRED, ticket = null, issue = issue)
    }
    fun dismissConfirmation() { if (state.phase == ReprocessPhase.CONFIRMING) state = state.copy(phase = ReprocessPhase.IDLE, ticket = null) }
    private fun preparationFailure(capture: Binding, generation: Long, issue: ReprocessIssue) {
        if (binding !== capture || epoch != generation) return
        if (issue == ReprocessIssue.AUTHENTICATION) { clear(); state = ReprocessUiState(issue = issue) }
        else state = state.copy(phase = ReprocessPhase.ERROR, ticket = null, issue = issue)
    }
    fun cancel() {
        if (!state.busy && state.phase != ReprocessPhase.CONFIRMING) return
        stop()
    }
    private fun stop() {
        epoch++; job?.cancel(); job = null
        state = when {
            state.phase in setOf(ReprocessPhase.SUBMITTING, ReprocessPhase.POLLING, ReprocessPhase.COMPARISON, ReprocessPhase.RECOVERY_REQUIRED) ||
                (state.phase == ReprocessPhase.PREPARING && attempted) -> state.copy(phase = ReprocessPhase.RECOVERY_REQUIRED,
                    ticket = null, comparison = null, issue = ReprocessIssue.CANCELED)
            state.phase in setOf(ReprocessPhase.PREPARING, ReprocessPhase.CONFIRMING) -> state.copy(phase = ReprocessPhase.IDLE, ticket = null, comparison = null)
            else -> state.copy(ticket = null)
        }
    }
    fun pause() { stop(); paused = true }
    fun clear() { epoch++; job?.cancel(); job = null; binding = null; attempted = false; paused = false; state = ReprocessUiState() }
    override fun onCleared() { clear(); super.onCleared() }
}
