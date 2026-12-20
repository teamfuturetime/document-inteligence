package vn.edu.docintel.android.source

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

/** ownerRevision changes on owner/login/backend intent; a gateway still verifies its actual lease. */
data class SourceContext(val ownerRevision: Long, val backend: String, val target: SourceTarget) {
    init { require(ownerRevision >= 0 && backend.isNotBlank()) }
    override fun toString() = "SourceContext[identity redacted]"
}
enum class SourcePhase { EMPTY, LOADING, READY, PAUSED, ERROR }
enum class SourceIssue { AUTHENTICATION, UNAVAILABLE, CAPACITY, TIMEOUT, INVALID_OR_UNREADABLE }
data class SourceUiState(
    val phase: SourcePhase = SourcePhase.EMPTY,
    val evidence: SourceEvidence? = null,
    val image: SourceImage? = null,
    val issue: SourceIssue? = null,
    val canRetry: Boolean = false,
) {
    override fun toString() = "SourceUiState[phase=$phase,content redacted]"
}

/** Main-thread state, process-local ownership. Bind/resume only reads; retry is explicit after errors. */
class SourceViewModel(private val timeoutMillis: Long = SourceLimits.TIMEOUT_MILLIS) : ViewModel() {
    init { require(timeoutMillis > 0) }
    var state by mutableStateOf(SourceUiState())
        private set
    private data class Binding(val context: SourceContext, val evidence: SourceEvidence, val gateway: SourceGateway)
    private var binding: Binding? = null
    private var epoch = 0L
    private var job: Job? = null
    fun isBoundTo(context: SourceContext) = binding?.context == context

    fun bind(context: SourceContext, evidence: SourceEvidence, gateway: SourceGateway) {
        sourceCheck(context.target == evidence.target)
        val previous = binding
        if (previous?.context == context && previous.evidence == evidence && state.phase != SourcePhase.PAUSED) return
        clear()
        binding = Binding(context, evidence, gateway)
        load()
    }

    fun retry() { if (state.phase == SourcePhase.ERROR) load() }

    private fun load() {
        val capture = binding ?: return
        val request = ++epoch
        job?.cancel()
        state.image?.close()
        state = SourceUiState(SourcePhase.LOADING, capture.evidence)
        job = viewModelScope.launch {
            try {
                withTimeout(timeoutMillis) {
                    capture.gateway.verify()
                    val image = capture.gateway.load(capture.evidence)
                    var published = false
                    try {
                        coroutineContext.ensureActive()
                        capture.gateway.verify()
                        sourceCheck(image.frame == capture.evidence.target.frame)
                        if (binding === capture && epoch == request) {
                            state = SourceUiState(SourcePhase.READY, capture.evidence, image)
                            published = true
                        }
                    } finally { if (!published) image.close() }
                }
            } catch (_: TimeoutCancellationException) { fail(capture, request, SourceIssue.TIMEOUT)
            } catch (canceled: CancellationException) { throw canceled
            } catch (failure: Exception) {
                val issue = when (failure) {
                    is SessionClient.StaleSessionException, is SessionClient.StatusException -> SourceIssue.AUTHENTICATION
                    is SourceHttpException -> if (failure.status == 404) SourceIssue.UNAVAILABLE else SourceIssue.INVALID_OR_UNREADABLE
                    is SourceBusyException -> SourceIssue.CAPACITY
                    else -> SourceIssue.INVALID_OR_UNREADABLE
                }
                fail(capture, request, issue)
            }
        }
    }

    private fun fail(capture: Binding, request: Long, issue: SourceIssue) {
        if (binding !== capture || epoch != request) return
        state = SourceUiState(SourcePhase.ERROR, issue = issue, canRetry = issue != SourceIssue.AUTHENTICATION)
        if (issue == SourceIssue.AUTHENTICATION) { binding = null; epoch++ }
    }

    fun pause() {
        epoch++; job?.cancel(); job = null
        val image = state.image
        state = SourceUiState(if (binding == null) SourcePhase.EMPTY else SourcePhase.PAUSED)
        image?.close()
    }

    fun clear() {
        epoch++; job?.cancel(); job = null; binding = null
        val image = state.image
        state = SourceUiState()
        image?.close()
    }

    override fun onCleared() { clear(); super.onCleared() }
}
