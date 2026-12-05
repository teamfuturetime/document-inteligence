package vn.edu.docintel.android.upload

import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.docintel.client.ApiTransport
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.SessionJson

/** Controlled ports + virtual scheduler; not backend/OCR acceptance. */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadViewModelTest {
    @After fun restoreMain() = Dispatchers.resetMain()
    private fun operation(): UploadOperation {
        val endpoint = BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true)
        val client = SessionClient(endpoint, { _, _ ->
            val json = """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}"""
            ApiTransport.Response(200, mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")), json.toByteArray())
        }, SessionJson())
        client.login("alpha", "synthetic-passphrase".toCharArray(), CallCancellation())
        return UploadOperation(client.lease(), SelectedImage(Uri.parse("content://controlled/input"), "image/png", null, 3, "c".repeat(64)), "hoa_don", "synthetic")
    }
    private fun document(status: String) = ProductDocument("d".repeat(32), "e".repeat(32), "hoa_don", "synthetic", "c".repeat(64), status, emptyList(), null, emptyMap())

    @Test fun onlyExplicitRetryResendsUnknownWriteWithTheSameKey() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val keys = mutableListOf<String>()
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation): ProductDocument {
                keys.add(operation.key)
                if (keys.size == 1) throw IOException("synthetic lost acknowledgement")
                return document("succeeded")
            }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument) = document("succeeded")
        }
        val model = UploadViewModel(); model.bind(1, 1); model.start(operation(), gateway); advanceUntilIdle()
        assertEquals(1, keys.size); assertTrue(model.state.canRetry)
        model.retry(); advanceUntilIdle(); assertEquals(listOf(keys[0], keys[0]), keys)
        assertEquals(UploadPhase.SUCCEEDED, model.state.phase)
        model.bind(1, 1); assertEquals(UploadPhase.SUCCEEDED, model.state.phase)
    }

    @Test fun retryAfterPollFailureUsesGetWithoutRepeatingUpload() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var uploads = 0; var polls = 0
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation): ProductDocument { uploads++; return document("queued") }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument {
                if (++polls == 1) throw IOException("synthetic offline")
                return document("succeeded")
            }
        }
        val model = UploadViewModel(); model.start(operation(), gateway); advanceUntilIdle()
        assertEquals(UploadPhase.ERROR, model.state.phase); assertNotNull(model.state.result)
        model.retry(); advanceUntilIdle()
        assertEquals(1, uploads); assertEquals(2, polls); assertEquals(UploadPhase.SUCCEEDED, model.state.phase)
    }

    @Test fun ownerChangeRejectsLateUncooperativeCompletion() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val settled = CompletableDeferred<Unit>()
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation) = withContext(NonCancellable) {
                release.await(); settled.complete(Unit); document("succeeded")
            }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument) = document("succeeded")
        }
        val model = UploadViewModel(); model.bind(1, 1); model.start(operation(), gateway); runCurrent()
        assertTrue(model.bind(2, 1)); release.complete(Unit); advanceUntilIdle(); settled.await()
        assertEquals(UploadPhase.EMPTY, model.state.phase); assertNull(model.state.result)
    }

    @Test fun pollingDeadlineStopsWithoutAutomaticPostReplay() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var uploads = 0
        val gateway = object : UploadGateway {
            override suspend fun upload(operation: UploadOperation): ProductDocument { uploads++; return document("queued") }
            override suspend fun poll(operation: UploadOperation, previous: ProductDocument) = document("running")
        }
        val model = UploadViewModel(30, 10); model.start(operation(), gateway); advanceUntilIdle()
        assertEquals(UploadIssue.TIMEOUT, model.state.issue); assertTrue(model.state.canRetry); assertEquals(1, uploads)
        model.bind(1, 1); model.bind(1, 2); assertEquals(UploadPhase.EMPTY, model.state.phase)
    }
}
