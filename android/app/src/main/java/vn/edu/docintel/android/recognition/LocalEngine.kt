package vn.edu.docintel.android.recognition

/** Display identity only: this never grants upload/reprocess admission or consults live settings. */
enum class LocalEngine {
    TESSERACT, PADDLEOCR, UNKNOWN;
    companion object {
        fun fromMetadata(value: String?): LocalEngine = when (value) {
            "tesseract" -> TESSERACT
            "paddleocr" -> PADDLEOCR
            else -> UNKNOWN
        }
    }
}

val RunRecognition.pending: Boolean get() = status in setOf("queued", "running")
/** Request metadata must never masquerade as execution, even if a queued payload names an engine. */
val RunRecognition.recordedLocalEngine: LocalEngine?
    get() = if (usedGoogle || pending) null else LocalEngine.fromMetadata(engine)
val RunRecognition.requestedEngine: LocalEngine?
    get() = if (usedGoogle) null else requestedLocalEngine?.let(LocalEngine::fromMetadata)
