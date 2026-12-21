package vn.edu.docintel.android.reprocess

import java.io.IOException
import vn.edu.docintel.android.upload.ProductDocument
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.recognition.RunRecognition

/** Captured selected detail identity; no picker URI, bytes, upload key or arbitrary endpoint. */
data class ReprocessTarget(val documentId: String, val runId: String, val sha256: String, val type: String, val origin: String,
    val provider: RecognitionProvider = RecognitionProvider.LOCAL) {
    init {
        require(id.matches(documentId) && id.matches(runId) && Regex("[0-9a-f]{64}").matches(sha256))
        require(type in setOf("hoa_don", "don_de_nghi") && origin in setOf("synthetic", "sample"))
        require(provider != RecognitionProvider.GOOGLE || type == "hoa_don")
    }
    fun verifyIdentity(value: ProductDocument) {
        if (value.documentId != documentId || value.sha256 != sha256 || value.documentType != type || value.dataOrigin != origin ||
            !id.matches(value.runId) || value.status !in setOf("queued", "running", "succeeded", "failed", "unavailable")) {
            throw IOException("Reprocess document identity changed")
        }
    }
    override fun toString() = "ReprocessTarget[identity redacted]"
    companion object {
        private val id = Regex("[0-9a-f]{32}")
        fun fromDocument(value: ProductDocument) = ReprocessTarget(value.documentId, value.runId, value.sha256, value.documentType, value.dataOrigin,
            if (RunRecognition.fromDocument(value).let { it.usedGoogle || it.errorCode?.startsWith("GEMINI_") == true } || value.invoice != null) RecognitionProvider.GOOGLE else RecognitionProvider.LOCAL)
    }
}

/** Built only from a freshly read terminal latest detail before explicit confirmation. */
class ReprocessTicket private constructor(val target: ReprocessTarget, private val googleConsented: Boolean = false) {
    val requiresGoogleConsent get() = target.provider == RecognitionProvider.GOOGLE
    internal fun consentingToGoogle(): ReprocessTicket {
        require(requiresGoogleConsent)
        return ReprocessTicket(target, true)
    }
    fun requireConsent() {
        if (requiresGoogleConsent && !googleConsented) throw vn.edu.docintel.android.upload.GoogleConsentException()
    }
    fun body(): ByteArray {
        requireConsent()
        val google = if (requiresGoogleConsent) ""","provider":"gemini","send_to_google":true""" else ""
        return """{"expected_run_id":"${target.runId}"$google}""".toByteArray(Charsets.UTF_8)
    }
    override fun toString() = "ReprocessTicket[identity redacted]"
    companion object {
        fun fromLatest(value: ProductDocument): ReprocessTicket {
            require(value.terminal && value.payload["is_latest_run"] == true && value.payload["latest_run_id"] == value.runId)
            return ReprocessTicket(ReprocessTarget.fromDocument(value))
        }
    }
}
