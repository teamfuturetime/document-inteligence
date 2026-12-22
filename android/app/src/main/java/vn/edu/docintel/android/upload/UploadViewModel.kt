package vn.edu.docintel.android.upload

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.docintel.client.SessionClient
import vn.edu.docintel.android.selection.ImageSelectionException
import vn.edu.docintel.android.selection.SelectedImage

enum class UploadPhase { EMPTY, UPLOADING, POLLING, SUCCEEDED, FAILED, UNAVAILABLE, PAUSED, ERROR }
enum class UploadIssue { CONNECTION_UNKNOWN, INPUT_CHANGED, INPUT_UNREADABLE, AUTHENTICATION, OWNER_CHANGED, NOT_READY, REJECTED, TIMEOUT }
data class UploadUiState(
    val phase: UploadPhase = UploadPhase.EMPTY,
    val result: ProductDocument? = null,
    val issue: UploadIssue? = null,
    val canRetry: Boolean = false,
    val pendingGoogle: GoogleUploadIntent? = null,
    val googleAttempt: Boolean = false,
) {
    val busy get() = phase in setOf(UploadPhase.UPLOADING, UploadPhase.POLLING)
}

/** Retains one operation/key through recreation; all retries are explicit user actions. */
class UploadViewModel(
    private val deadlineMillis: Long = 120_000,
    private val pollIntervalMillis: Long = 1_000,
) : ViewModel() {
    init { require(deadlineMillis > 0 && pollIntervalMillis > 0) }
    var state by mutableStateOf(UploadUiState())
        private set
    private var operation: UploadOperation? = null
    private var gateway: UploadGateway? = null
    private var job: Job? = null
    private var epoch = 0L
    private var ownerRevision: Long? = null
    private var selectionRevision: Long? = null
    private var activeGoogle: GoogleUploadIntent? = null

    /** Consume only the currently prepared approval on an explicit Send click. */
    fun startPreparedGoogle(client: SessionClient, image: SelectedImage, context: ConsentContext, port: UploadGateway) {
        if (state.busy || state.result != null) return
        val previous = operation
        if (previous != null && (!state.canRetry || previous.provider != vn.edu.docintel.android.session.RecognitionProvider.GOOGLE)) return
        val intent = state.pendingGoogle ?: return
        intent.verify(client, image, context)
        val consent = GoogleUploadConsent.confirm(intent.lease, intent.image, context.kind, context.origin,
            intent.consent.rights, intent.consent.send, intent.consent::approve)
        consent.bindModel(requireNotNull(context.model), previous)
        val value = consent.operation()
        // Transfer ownership without revoking the approval that transport still checks.
        state = state.copy(pendingGoogle = null)
        clear()
        activeGoogle = intent
        operation = value; gateway = port
        execute()
    }

    /** Called by the coordinator; repeated composition/rotation with identical revisions is safe. */
    fun bind(owner: Long, selection: Long): Boolean {
        val ownerChanged = ownerRevision != null && ownerRevision != owner
        val inputChanged = selectionRevision != null && selectionRevision != selection
        if (ownerChanged || inputChanged) clear()
        ownerRevision = owner; selectionRevision = selection
        return ownerChanged
    }

    fun start(value: UploadOperation, port: UploadGateway) {
        if (state.busy) return
        clear()
        operation = value; gateway = port
        execute()
    }

    fun retry() {
        if (state.result == null && operation?.googleModel != null) return // Reconfirm before another POST.
        if (state.canRetry && !state.busy) execute()
    }

    fun cancel() {
        clearGoogleConsent()
        epoch++; job?.cancel()
        if (operation != null && state.busy) state = state.copy(phase = UploadPhase.PAUSED, canRetry = true)
    }

    fun prepareGoogle(intent: GoogleUploadIntent) {
        if (state.pendingGoogle?.consent === intent.consent) return
        clearGoogleConsent()
        state = state.copy(pendingGoogle = intent)
    }
    fun clearGoogleConsent() {
        state.pendingGoogle?.revoke()
        activeGoogle?.revoke(); activeGoogle = null
        state = state.copy(pendingGoogle = null)
    }

    fun clear() {
        clearGoogleConsent()
        epoch++; job?.cancel(); operation = null; gateway = null
        state = UploadUiState()
    }

    private fun execute() {
        val current = operation ?: return
        val port = gateway ?: return
        job?.cancel()
        val request = ++epoch
        val previous = state.result
        state = UploadUiState(if (previous == null) UploadPhase.UPLOADING else UploadPhase.POLLING, previous,
            googleAttempt = current.googleModel != null)
        job = viewModelScope.launch {
            try {
                withTimeout(deadlineMillis) {
                    var result = previous ?: port.upload(current)
                    current.verify(result, previous)
                    while (!result.terminal) {
                        if (request != epoch) return@withTimeout
                        state = state.copy(phase = UploadPhase.POLLING, result = result)
                        delay(pollIntervalMillis)
                        result = port.poll(current, result).also { current.verify(it, result) }
                    }
                    if (request == epoch) state = state.copy(phase = when (result.status) {
                        "succeeded" -> UploadPhase.SUCCEEDED
                        "failed" -> UploadPhase.FAILED
                        else -> UploadPhase.UNAVAILABLE
                    }, result = result)
                }
            } catch (_: TimeoutCancellationException) {
                if (request == epoch) state = state.copy(phase = UploadPhase.ERROR, issue = UploadIssue.TIMEOUT, canRetry = true)
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (failure: Exception) {
                if (request == epoch) {
                    val issue = when (failure) {
                        is GoogleConsentException -> UploadIssue.NOT_READY
                        is InputChangedException -> UploadIssue.INPUT_CHANGED
                        is ImageSelectionException, is SecurityException, is InputCapacityException -> UploadIssue.INPUT_UNREADABLE
                        is SessionClient.StaleSessionException -> UploadIssue.OWNER_CHANGED
                        is SessionClient.StatusException -> UploadIssue.AUTHENTICATION
                        is UploadNotReadyException -> UploadIssue.NOT_READY
                        is ProductStatusException -> if (failure.status in setOf(429, 503)) UploadIssue.NOT_READY else UploadIssue.REJECTED
                        else -> UploadIssue.CONNECTION_UNKNOWN
                    }
                    state = state.copy(phase = UploadPhase.ERROR, issue = issue,
                        canRetry = issue in setOf(UploadIssue.CONNECTION_UNKNOWN, UploadIssue.NOT_READY))
                }
            }
        }
    }
}
