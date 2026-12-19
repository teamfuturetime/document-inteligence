package vn.edu.docintel.android.session

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import org.docintel.client.ApiTransport
import org.docintel.client.CallCancellation

data class BackendStatus(
    val ready: Boolean,
    val ocrReady: Boolean,
    val authMode: String,
    val maxUploadBytes: Long = 5_242_880,
    val uploadMediaTypes: Set<String> = setOf("image/png", "image/jpeg", "application/pdf"),
    val providerMode: String = "unconfigured",
    val supportedSchemas: Set<String> = emptySet(),
    val features: Map<String, String> = emptyMap(),
    val geminiModel: String? = null,
    val geminiError: String? = null,
)

/** Public, bounded reads only; readiness 503 is a reported state, never a fixture fallback. */
class BackendProbe(private val transport: ApiTransport) {
    fun read(cancellation: CallCancellation): BackendStatus {
        val response = get("readiness", setOf(200, 503), cancellation)
        var ready = false
        var auth = ""
        JsonContract.read(response.body()) {
            fields(setOf("status", "app_version", "lifecycle", "database", "worker", "provider", "provider_check", "provider_mode", "auth_mode")) {
                when (it) {
                    "status" -> { val value = text(); expect(value in setOf("ready", "not_ready")); ready = value == "ready" }
                    "app_version" -> text()
                    "lifecycle" -> expect(text() in setOf("not_started", "starting", "running", "stopping", "stopped"))
                    "database" -> expect(text() in setOf("not_checked", "ready", "unavailable", "unsupported_schema"))
                    "worker" -> expect(text() in setOf("not_started", "disabled", "ready", "stopped"))
                    "provider" -> expect(text() in setOf("not_checked", "ready", "unconfigured", "fixture", "unavailable"))
                    "provider_check" -> expect(text() == "startup_snapshot")
                    "provider_mode" -> expect(text() in setOf("unconfigured", "fixture", "tesseract"))
                    "auth_mode" -> { auth = text(); expect(auth in setOf("local", "session")) }
                }
            }
        }
        expect(ready == (response.status == 200))
        var ocrReady = false
        var maxBytes = 0L
        val mediaTypes = mutableSetOf<String>()
        var providerMode = ""
        val schemas = mutableSetOf<String>()
        val features = mutableMapOf<String, String>()
        var geminiModel: String? = null
        var geminiError: String? = null
        val googleFields = mutableSetOf<String>()
        JsonContract.read(get("capabilities", setOf(200), cancellation).body()) {
            fields(
                required = setOf("provider_mode", "ocr_ready", "max_upload_bytes", "upload_media_types",
                    "model_benchmark_status", "supported_schemas", "features"),
                optional = setOf("gemini_model", "gemini_error"),
            ) {
                when (it) {
                    "gemini_model" -> { googleFields.add(it); geminiModel = nullableText() }
                    "gemini_error" -> { googleFields.add(it); geminiError = nullableText() }
                    "provider_mode" -> { providerMode = text(); expect(providerMode in setOf("unconfigured", "fixture", "tesseract")) }
                    "ocr_ready" -> { expect(peek() == JsonToken.BOOLEAN); ocrReady = nextBoolean() }
                    "max_upload_bytes" -> { expect(peek() == JsonToken.NUMBER); maxBytes = nextLong(); expect(maxBytes > 0) }
                    "upload_media_types" -> strings { expect(it in setOf("image/png", "image/jpeg", "application/pdf")); mediaTypes.add(it) }
                    "model_benchmark_status" -> expect(text() == "not_measured")
                    "supported_schemas" -> strings { schemas.add(it) }
                    "features" -> {
                        beginObject()
                        val seen = mutableSetOf<String>()
                        while (hasNext()) {
                            val name = nextName()
                            expect(seen.add(name))
                            val value = text()
                            expect(value in setOf("implemented", "fixture", "planned", "unavailable"))
                            features[name] = value
                        }
                        endObject()
                    }
                }
            }
        }
        // Old servers omit both fields. A partial new contract must not grant Google access.
        expect(googleFields.isEmpty() || googleFields.size == 2)
        return BackendStatus(ready, ocrReady, auth, maxBytes, mediaTypes.toSet(), providerMode,
            java.util.Collections.unmodifiableSet(schemas), java.util.Collections.unmodifiableMap(features),
            geminiModel, geminiError)
    }

    private fun get(name: String, statuses: Set<Int>, cancellation: CallCancellation): ApiTransport.Response {
        val request = ApiTransport.Request("GET", "/api/v1/$name", mapOf("Accept" to "application/json"), byteArrayOf())
        try {
            return transport.execute(request, cancellation).also {
                if (it.status !in statuses) throw IOException("Backend operational request rejected")
            }
        } finally { request.discard() }
    }
}

private fun expect(valid: Boolean) { if (!valid) throw IOException("Invalid backend operational contract") }
private fun JsonReader.strings(check: (String) -> Unit) {
    beginArray()
    while (hasNext()) check(text())
    endArray()
}
