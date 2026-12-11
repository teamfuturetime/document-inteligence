package vn.edu.docintel.android.upload

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import vn.edu.docintel.android.selection.ContentImageReader
import vn.edu.docintel.android.selection.ImagePreview
import vn.edu.docintel.android.session.SessionJson

/** Disposable real-backend helpers. Never log credentials, keys or response payloads. */
internal class NativeRecoveryFixture private constructor(val preview: ImagePreview) : AutoCloseable {
    val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
    val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    val transport = HttpUrlConnectionTransport(endpoint)
    val client = SessionClient(endpoint, transport, SessionJson())
    val gateway = AndroidUploadGateway(resolver, endpoint, client)
    val model = main { UploadViewModel(pollIntervalMillis = 100) }

    init { login("alpha") }

    fun login(name: String) = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())

    fun operation() = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")

    fun request(path: String): ApiTransport.Response {
        val request = ApiTransport.Request("GET", path, client.lease().headers(), byteArrayOf())
        return try { transport.execute(request, CallCancellation()) } finally { request.discard() }
    }

    fun count(): Int {
        val response = request("/api/v1/documents")
        assertEquals(200, response.status)
        return JSONObject(String(response.body(), Charsets.UTF_8)).getInt("total")
    }

    fun state() = main { model.state }

    suspend fun awaitPhase(phase: UploadPhase) = withTimeout(90_000) {
        while (state().phase != phase) delay(50)
        state()
    }

    /** Flush both lifecycle-like bind actions and the main queue before inspecting replay counts. */
    fun reconnectWithoutRetry() {
        client.refresh(CallCancellation())
        main { model.bind(1, 1); model.bind(1, 1) }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    override fun close() {
        main { model.clear() }
        try { client.logout(CallCancellation()) } finally { preview.bitmap.recycle() }
    }

    companion object {
        suspend fun create(): NativeRecoveryFixture {
            val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
            val preview = ContentImageReader(resolver).read(Uri.parse("content://vn.edu.docintel.android.test.images/invoice"))
            return try { NativeRecoveryFixture(preview) }
            catch (failure: Exception) { preview.bitmap.recycle(); throw failure }
        }

        fun <T> main(block: () -> T): T {
            var value: Result<T>? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync { value = runCatching(block) }
            return checkNotNull(value).getOrThrow()
        }
    }
}
