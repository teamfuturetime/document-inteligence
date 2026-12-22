package vn.edu.docintel.android.review

import java.io.IOException
import java.io.InterruptedIOException
import kotlinx.coroutines.TimeoutCancellationException
import org.docintel.client.SessionClient

/** Redacted operation state only: never stores exception text, document data or destination URI. */
enum class ExportPhase { CHOOSER, DOWNLOAD, DESTINATION, POST_WRITE_VERIFY }
enum class ExportFailureReason { TRANSPORT, CONTRACT, PERMISSION, IO, DEADLINE, SNAPSHOT, SESSION, LAUNCH, REJECTED }
data class ExportFailure(val phase: ExportPhase, val reason: ExportFailureReason, val fileMayExist: Boolean) {
    companion object {
        fun at(phase: ExportPhase, failure: Exception): ExportFailure {
            val reason = when {
                phase == ExportPhase.CHOOSER -> ExportFailureReason.LAUNCH
                failure is ReviewContextException || failure is SessionClient.StaleSessionException || failure is SessionClient.StatusException -> ExportFailureReason.SESSION
                failure is ReviewHttpException && failure.status == 409 -> ExportFailureReason.SNAPSHOT
                failure is TimeoutCancellationException || failure is InterruptedIOException -> ExportFailureReason.DEADLINE
                failure is ReviewContractException -> ExportFailureReason.CONTRACT
                phase == ExportPhase.DESTINATION && failure is SecurityException -> ExportFailureReason.PERMISSION
                phase == ExportPhase.DESTINATION -> ExportFailureReason.IO
                failure is ReviewHttpException && failure.status in setOf(400, 403, 404, 413, 422) -> ExportFailureReason.REJECTED
                else -> ExportFailureReason.TRANSPORT
            }
            // CreateDocument may already have created/truncated an empty file before
            // download begins. An error must never imply the destination is absent.
            return ExportFailure(phase, reason, phase != ExportPhase.CHOOSER)
        }
    }
}

class ReviewContractException(cause: Throwable? = null) : IOException("Invalid review response contract", cause)
