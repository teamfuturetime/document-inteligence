package vn.edu.docintel.android.upload

import android.content.ContentResolver
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import vn.edu.docintel.android.session.BackendProbe
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider

interface UploadGateway {
    suspend fun upload(operation: UploadOperation): ProductDocument
    suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument
}

class AndroidUploadGateway(
    resolver: ContentResolver,
    endpoint: BackendEndpoint,
    private val session: SessionClient,
) : UploadGateway {
    private val input = UploadInput(resolver)
    private val probe = BackendProbe(HttpUrlConnectionTransport(endpoint))
    private val http = ProductHttp(endpoint, session)

    private suspend fun <T> call(action: (CallCancellation) -> T): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val cancellation = CallCancellation()
            continuation.invokeOnCancellation { cancellation.cancel() }
            try { continuation.resume(action(cancellation)) }
            catch (failure: Exception) { continuation.resumeWithException(failure) }
        }
    }

    override suspend fun upload(operation: UploadOperation): ProductDocument {
        session.verify(operation.lease, 0)
        operation.requireConsent()
        checkAdmission(call(probe::read), operation)
        var bytes: ByteArray? = null
        try {
            bytes = input.read(operation.image)
            return call { http.upload(operation, checkNotNull(bytes), it) }.also { operation.verify(it) }
        } finally { bytes?.fill(0) }
    }

    override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument =
        call { http.document(operation.lease, previous.documentId, it) }.also { operation.verify(it, previous) }
}

fun checkAdmission(status: BackendStatus, operation: UploadOperation) {
    operation.requireConsent()
    if (operation.googleModel != null && operation.googleModel != status.geminiModel) {
        throw GoogleConsentException()
    }
    if (!UploadAdmission.ready(status, operation.documentType, operation.provider,
        operation.image.sizeBytes, operation.image.mimeType)) {
        throw UploadNotReadyException()
    }
}

class UploadNotReadyException : IOException("Backend is not ready for this input")
