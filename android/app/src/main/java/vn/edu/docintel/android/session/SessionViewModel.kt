package vn.edu.docintel.android.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.Arrays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.docintel.client.BackendEndpoint
import org.docintel.client.SessionClient
import org.docintel.client.SessionCodec
import vn.edu.docintel.android.BuildConfig

enum class SessionIssue { CONFIGURATION, CREDENTIALS, UNAUTHORIZED, FORBIDDEN, CONNECTION, SESSION_REQUIRED, LOGOUT_UNCONFIRMED }

data class SessionUiState(
    val configured: Boolean = false,
    val busy: Boolean = false,
    val ownerId: String? = null,
    val verified: Boolean = false,
    val backend: BackendStatus? = null,
    val issue: SessionIssue? = null,
    val diagnostics: ConnectionDiagnostics? = null,
)

/** Process-local state survives rotation; no credentials, cookies or CSRF in SavedState. */
class SessionViewModel(
    private val createGateway: (BackendEndpoint) -> SessionGateway = { PlatformSessionGateway(it) },
    private val debug: Boolean = BuildConfig.DEBUG,
) : ViewModel() {
    var settings by mutableStateOf(ConnectionSettings.defaults(debug))
        private set
    var state by mutableStateOf(SessionUiState())
        private set
    private var gateway: SessionGateway? = null
    private var operation: Job? = null
    private var epoch = 0L
    private var knownOwner: String? = null
    var ownerRevision by mutableStateOf(0L)
        private set

    fun configure(value: ConnectionSettings) {
        disconnect()
        settings = value
        val endpoint = try { value.endpoint(debug) } catch (_: IllegalArgumentException) {
            state = SessionUiState(issue = SessionIssue.CONFIGURATION); return
        }
        gateway = createGateway(endpoint)
        state = SessionUiState(configured = true)
        refresh()
    }

    fun refresh() {
        val current = gateway ?: return
        perform {
            val backend = current.probe()
            if (backend.authMode != "session") {
                current.forget()
                SessionUiState(configured = true, backend = backend, issue = SessionIssue.SESSION_REQUIRED)
            } else ready(backend, current.refresh()).copy(diagnostics = ConnectionDiagnostics.from(backend))
        }
    }

    fun login(username: String, password: CharArray) {
        val current = gateway
        if (current == null) { Arrays.fill(password, '\u0000'); return }
        knownOwner = null
        ownerRevision++
        val secret = password.clone()
        Arrays.fill(password, '\u0000')
        val backend = state.backend
        perform {
            try { ready(backend, current.login(username, secret)) }
            finally { Arrays.fill(secret, '\u0000') }
        }
        // Also erase if a queued coroutine is cancelled before its body starts.
        operation?.invokeOnCompletion { Arrays.fill(secret, '\u0000') }
    }

    fun logout() {
        val current = gateway ?: return
        knownOwner = null
        ownerRevision++
        val backend = state.backend
        operation?.cancel()
        // Intent invalidates credentials even if the main launch or IO dispatch never runs.
        val pending = try { current.prepareLogout() }
        catch (_: IOException) {
            current.forget()
            perform { SessionUiState(configured = true, backend = backend, issue = SessionIssue.LOGOUT_UNCONFIRMED) }
            return
        }
        perform {
            try { pending.send(); SessionUiState(configured = true, verified = true, backend = backend) }
            catch (failure: CancellationException) { throw failure }
            catch (_: IOException) { SessionUiState(configured = true, backend = backend, issue = SessionIssue.LOGOUT_UNCONFIRMED) }
            finally { pending.close() }
        }
        // A launch canceled before its body starts must still drop its captured request.
        operation?.invokeOnCompletion { pending.close() }
    }

    fun cancel() {
        knownOwner = null
        ownerRevision++
        epoch++
        operation?.cancel()
        gateway?.forget()
        state = SessionUiState(configured = gateway != null, backend = state.backend)
    }

    fun disconnect() {
        cancel()
        gateway = null
        state = SessionUiState()
    }

    /** Backgrounding hides verified ownership until resume validates with the server. */
    fun background() {
        epoch++
        operation?.cancel()
        state = state.copy(busy = false, ownerId = null, verified = false, diagnostics = null)
    }

    private fun ready(backend: BackendStatus?, session: SessionCodec.State) = SessionUiState(
        configured = true, verified = true, backend = backend, ownerId = session.userId,
    )

    fun productClient(): SessionClient? = if (state.verified && state.ownerId != null) gateway?.productClient() else null

    private fun perform(action: suspend () -> SessionUiState) {
        operation?.cancel()
        val request = ++epoch
        state = state.copy(busy = true, ownerId = null, verified = false, issue = null, diagnostics = null)
        operation = viewModelScope.launch {
            val result = try { action() }
            catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) {
                val issue = when (failure) {
                    is SessionClient.StatusException -> when (failure.status) {
                        401 -> SessionIssue.UNAUTHORIZED
                        403 -> SessionIssue.FORBIDDEN
                        else -> SessionIssue.CONNECTION
                    }
                    is IllegalArgumentException -> SessionIssue.CREDENTIALS
                    else -> SessionIssue.CONNECTION
                }
                state.copy(busy = false, ownerId = null, verified = false, issue = issue)
            }
            if (request == epoch) {
                // A definitive 401 retires retained drafts even if the next login has the same ID.
                if (result.issue == SessionIssue.UNAUTHORIZED && knownOwner != null) {
                    knownOwner = null
                    ownerRevision++
                } else if (result.verified && result.ownerId != knownOwner) {
                    knownOwner = result.ownerId
                    ownerRevision++
                }
                state = result
            }
        }
    }

    override fun onCleared() {
        gateway?.forget()
        super.onCleared()
    }
}
