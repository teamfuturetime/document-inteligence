package vn.edu.docintel.android.recognition

import java.io.IOException
import vn.edu.docintel.android.upload.ProductDocument

enum class RecognitionFailure { KEY, QUOTA, TIMEOUT, RESPONSE, BLOCKED, CONFIG_CHANGED, CONFIGURATION, NETWORK, UNAVAILABLE, OTHER }

/** Server-reported execution metadata. A named fallback is not evidence of success. */
data class RunRecognition(val provider: String?, val model: String?, val primaryModel: String?, val primaryError: String?,
    val errorCode: String?, val status: String,
    val engine: String? = null, val engineVersion: String? = null, val requestedLocalEngine: String? = null) {
    val usedGoogle get() = provider == "gemini"
    val fallbackSucceeded get() = status == "succeeded" && errorCode == null && usedGoogle && model != null && primaryModel != null && model != primaryModel && primaryError != null
    val failure get() = classify(errorCode)
    override fun toString() = "RunRecognition[status=$status,metadata redacted]"
    companion object {
        fun fromDocument(document: ProductDocument): RunRecognition {
            val raw = document.payload["run"]
            return fromWire(raw as? Map<*, *> ?: if(raw == null) emptyMap<Any,Any>() else invalid(), document.status)
        }
        fun fromWire(run: Map<*, *>, status: String): RunRecognition {
            val raw = run["metadata"]
            val metadata = raw as? Map<*, *> ?: if(raw == null) emptyMap<Any,Any>() else invalid()
            fun text(value: Any?): String? = value?.let { (it as? String)?.takeIf { s -> s.isNotBlank() && s.length <= 1024 } ?: invalid() }
            return RunRecognition(text(metadata["provider"]),text(metadata["model"]),text(metadata["primary_model"]),
                text(metadata["primary_error"]),text(run["error_code"]),status,
                text(metadata["engine"]), text(metadata["engine_version"]), text(metadata["local_engine"]))
        }
        fun classify(code: String?): RecognitionFailure? = when(code) {
            null -> null
            "GEMINI_AUTH", "GEMINI_MISSING_KEY" -> RecognitionFailure.KEY
            "GEMINI_QUOTA" -> RecognitionFailure.QUOTA
            "GEMINI_TIMEOUT" -> RecognitionFailure.TIMEOUT
            "GEMINI_INVALID_RESPONSE", "GEMINI_TRUNCATED", "GEMINI_BAD_REQUEST" -> RecognitionFailure.RESPONSE
            "GEMINI_BLOCKED" -> RecognitionFailure.BLOCKED
            "GEMINI_CONFIG_CHANGED" -> RecognitionFailure.CONFIG_CHANGED
            "GEMINI_DISABLED", "GEMINI_INVALID_MODEL" -> RecognitionFailure.CONFIGURATION
            "GEMINI_NETWORK" -> RecognitionFailure.NETWORK
            "GEMINI_MODEL_UNAVAILABLE", "GEMINI_UNAVAILABLE", "PROVIDER_UNAVAILABLE" -> RecognitionFailure.UNAVAILABLE
            else -> RecognitionFailure.OTHER
        }
        private fun invalid(): Nothing = throw IOException("Invalid recognition metadata")
    }
}
