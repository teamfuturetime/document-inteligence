package vn.edu.docintel.android.upload

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

/** ContentResolver → raw bytes/202 → real backend worker/Tesseract → bounded native poll. */
class NativeUploadProofTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val uri = Uri.parse("content://vn.edu.docintel.android.test.images/invoice")
    private val endpoint = BackendEndpoint("http://10.0.2.2:18098", "http://localhost:5173", true)
    private fun session(endpoint: BackendEndpoint = this.endpoint): SessionClient =
        SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson()).also {
            it.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
        }
    private fun count(client: SessionClient): Int {
        val request = ApiTransport.Request("GET", "/api/v1/documents", client.lease().headers(), byteArrayOf())
        val response = try { HttpUrlConnectionTransport(endpoint).execute(request, CallCancellation()) } finally { request.discard() }
        assertEquals(200, response.status)
        return JSONObject(String(response.body())).getInt("total")
    }

    @Test fun rawSyntheticUriReachesRealOcrAndSameOperationRetryCreatesOneDocument() = runBlocking<Unit> {
        verifyRawUpload(uri, "image/png")
    }

    @Test fun rawSyntheticJpegUsesEncodedBytesAndSameOperationRetry() = runBlocking<Unit> {
        verifyRawUpload(Uri.parse("content://vn.edu.docintel.android.test.images/invoice-jpeg"), "image/jpeg")
    }

    private suspend fun verifyRawUpload(uri: Uri, expectedMime: String) {
        val client = session(); val preview = ContentImageReader(resolver).read(uri)
        try {
            assertEquals(expectedMime, preview.image.mimeType)
            val before = count(client)
            val operation = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            val gateway = AndroidUploadGateway(resolver, endpoint, client)
            var result = gateway.upload(operation)
            val repeated = gateway.upload(operation)
            assertEquals(result.documentId, repeated.documentId)
            assertEquals(result.runId, repeated.runId)
            result = withTimeout(90_000) {
                while (!result.terminal) { delay(200); result = gateway.poll(operation, result) }
                result
            }
            assertEquals("succeeded", result.status)
            assertEquals(preview.image.sha256, result.sha256)
            assertEquals(5, result.machineFields.size)
            val metadata = objectValue(objectValue(result.payload["run"])["metadata"])
            assertNotNull(metadata["engine_version"])
            assertEquals(before + 1, count(client))
        } finally { preview.bitmap.recycle(); client.logout(CallCancellation()) }
    }

    @Test fun ownerChangeAndChangedInputCannotDispatchAnotherUpload() = runBlocking<Unit> {
        val client = session(); val preview = ContentImageReader(resolver).read(uri)
        try {
            val gateway = AndroidUploadGateway(resolver, endpoint, client)
            val before = count(client)
            val changed = UploadOperation(client.lease(), preview.image.copy(sha256 = "0".repeat(64)), "hoa_don", "synthetic")
            assertThrows(InputChangedException::class.java) { runBlocking { gateway.upload(changed) } }
            assertEquals(before, count(client))
            val old = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            client.login("beta", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            val betaBefore = count(client)
            assertThrows(SessionClient.StaleSessionException::class.java) { runBlocking { gateway.upload(old) } }
            assertEquals(betaBefore, count(client))
        } finally { preview.bitmap.recycle(); client.logout(CallCancellation()) }
    }

    @Test fun unconfiguredBackendIsRejectedBeforeAWrite() = runBlocking<Unit> {
        val unready = BackendEndpoint("http://10.0.2.2:18096", "http://localhost:5173", true)
        val client = session(unready); val preview = ContentImageReader(resolver).read(uri)
        try {
            val operation = UploadOperation(client.lease(), preview.image, "hoa_don", "synthetic")
            assertThrows(UploadNotReadyException::class.java) {
                runBlocking { AndroidUploadGateway(resolver, unready, client).upload(operation) }
            }
        } finally { preview.bitmap.recycle(); client.logout(CallCancellation()) }
    }
}
