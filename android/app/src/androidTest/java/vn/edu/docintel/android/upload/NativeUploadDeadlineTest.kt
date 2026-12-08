package vn.edu.docintel.android.upload

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.ContentImageReader
import vn.edu.docintel.android.session.SessionJson

/** Real provider gate + production ViewModel/gateway/input + ready native backend. */
class NativeUploadDeadlineTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val authority = Uri.parse("content://vn.edu.docintel.android.test.images")
    private val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
    private fun count(client: SessionClient): Int {
        val request = ApiTransport.Request("GET", "/api/v1/documents", client.lease().headers(), byteArrayOf())
        val response = try { HttpUrlConnectionTransport(endpoint).execute(request, CallCancellation()) } finally { request.discard() }
        assertEquals(200, response.status)
        return JSONObject(String(response.body())).getInt("total")
    }

    @Test fun timeoutPublishesWhileProviderOpenIsStillHeldAndNeverPostsAfterRelease() = runBlocking {
        val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
        client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
        val preview = ContentImageReader(resolver).read(Uri.withAppendedPath(authority, "png"))
        val model = withContext(Dispatchers.Main) { UploadViewModel(1500, 100) }
        val completed = CompletableDeferred<Unit>()
        val production = AndroidUploadGateway(resolver, endpoint, client)
        val observed = object : UploadGateway by production {
            override suspend fun upload(operation: UploadOperation): ProductDocument = try { production.upload(operation) }
            finally { completed.complete(Unit) }
        }
        val before = count(client)
        resolver.call(authority, "hold", null, null)
        try {
            val operation = UploadOperation(client.lease(), preview.image.copy(uri = Uri.withAppendedPath(authority, "held")), "hoa_don", "synthetic")
            withContext(Dispatchers.Main) { model.start(operation, observed) }
            withTimeout(5000) {
                while (resolver.call(authority, "started", null, null)?.getBoolean("started") != true) delay(10)
            }
            val timedOut = withTimeoutOrNull(3000) {
                while (withContext(Dispatchers.Main) { model.state.issue != UploadIssue.TIMEOUT }) delay(10)
                true
            }
            assertEquals("TIMEOUT must publish before releasing the provider: ${withContext(Dispatchers.Main) { model.state }}", true, timedOut)
            val state = withContext(Dispatchers.Main) { model.state }
            assertEquals(UploadPhase.ERROR, state.phase); assertFalse(state.busy)
            assertTrue(state.canRetry); assertNull(state.result)
            assertEquals(before, count(client))
        } finally {
            withContext(Dispatchers.Main) { model.clear() }
            resolver.call(authority, "release", null, null)
            withTimeout(10000) { completed.await() }
            withTimeout(10000) { while (inputReadsInFlight != 0) delay(10) }
            assertEquals("Canceled URI work must not send a late POST", before, count(client))
            preview.bitmap.recycle(); client.logout(CallCancellation())
        }
    }
}
