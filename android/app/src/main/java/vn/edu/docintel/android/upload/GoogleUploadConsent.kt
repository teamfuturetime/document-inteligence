package vn.edu.docintel.android.upload

import java.io.IOException
import java.util.UUID
import org.docintel.client.SessionClient
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.RecognitionProvider

/** Explicit per-selection consent in RAM. #221 owns presentation and context invalidation. */
class GoogleUploadConsent private constructor(
    private val lease: SessionClient.Lease,
    private val image: SelectedImage,
    private val documentType: String,
    private val dataOrigin: String,
    private val approvalCurrent: () -> Boolean,
) {
    private var key = UUID.randomUUID().toString()
    internal var model: String? = null
        private set

    internal fun bindModel(selected: String, previous: UploadOperation?) {
        require(selected.isNotBlank() && model == null)
        if (previous != null) {
            require(previous.provider == RecognitionProvider.GOOGLE && previous.image === image &&
                previous.documentType == documentType && previous.dataOrigin == dataOrigin)
            key = previous.key
        }
        model = selected
    }
    @Volatile private var active = true

    /** Repeated construction for this consent reuses the same operation key. Never sends. */
    fun operation(): UploadOperation {
        if (!active || !approvalCurrent()) throw GoogleConsentException()
        return UploadOperation(lease, image, documentType, dataOrigin, key, RecognitionProvider.GOOGLE, this)
    }
    fun revoke() { active = false }
    internal fun verify(operation: UploadOperation) {
        if (!active || !approvalCurrent() || operation.lease !== lease || operation.image !== image || operation.documentType != documentType ||
            operation.dataOrigin != dataOrigin || operation.provider != RecognitionProvider.GOOGLE || operation.key != key) {
            throw GoogleConsentException()
        }
    }
    override fun toString() = "GoogleUploadConsent[context redacted]"
    companion object {
        /** UI must separately explain fallback/fees; both affirmative decisions are required. */
        fun confirm(lease: SessionClient.Lease, image: SelectedImage, documentType: String, dataOrigin: String,
            sampleRightsConfirmed: Boolean, sendToGoogle: Boolean, approvalCurrent: () -> Boolean = { true }): GoogleUploadConsent {
            require(sampleRightsConfirmed && sendToGoogle && documentType == "hoa_don" && dataOrigin in setOf("synthetic", "sample"))
            return GoogleUploadConsent(lease, image, documentType, dataOrigin, approvalCurrent)
        }
    }
}
class GoogleConsentException : IOException("Google send consent is missing or no longer current")
