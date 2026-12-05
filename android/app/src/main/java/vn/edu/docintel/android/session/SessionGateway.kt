package vn.edu.docintel.android.session

import java.util.Arrays
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.docintel.client.SessionCodec

interface SessionGateway {
    suspend fun probe(): BackendStatus
    suspend fun refresh(): SessionCodec.State
    suspend fun login(username: String, password: CharArray): SessionCodec.State
    /** Clears the local session immediately; only delivery may suspend or be canceled. */
    fun prepareLogout(): LogoutDelivery
    fun forget()
    fun productClient(): SessionClient? = null
}

interface LogoutDelivery : AutoCloseable {
    suspend fun send()
    override fun close()
}

/** One client/jar per endpoint. Blocking platform IO runs off main with disconnect on cancel. */
class PlatformSessionGateway(
    endpoint: BackendEndpoint,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    transport: ApiTransport = HttpUrlConnectionTransport(endpoint),
) : SessionGateway {
    private val client = SessionClient(endpoint, transport, SessionJson())
    private val probe = BackendProbe(transport)

    private suspend fun <T> call(action: (CallCancellation) -> T): T = withContext(ioDispatcher) {
        suspendCancellableCoroutine { continuation ->
            val cancellation = CallCancellation()
            continuation.invokeOnCancellation { cancellation.cancel() }
            try { continuation.resume(action(cancellation)) }
            catch (failure: Exception) { continuation.resumeWithException(failure) }
        }
    }

    override suspend fun probe() = call(probe::read)
    override suspend fun refresh() = call(client::refresh)
    override suspend fun login(username: String, password: CharArray): SessionCodec.State = try {
        call { client.login(username, password, it) }
    } finally { Arrays.fill(password, '\u0000') }
    override fun prepareLogout(): LogoutDelivery {
        val pending = client.prepareLogout()
        return object : LogoutDelivery {
            override suspend fun send() = call(pending::send)
            override fun close() = pending.close()
        }
    }
    override fun forget() = client.forget()
    override fun productClient(): SessionClient = client
}
