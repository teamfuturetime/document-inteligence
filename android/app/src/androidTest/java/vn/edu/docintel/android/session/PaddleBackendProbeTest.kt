package vn.edu.docintel.android.session

import java.io.IOException
import org.docintel.client.ApiTransport
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Test

/** Actual Android JsonReader; these transport-controlled cases do not run Paddle/OCR. */
class PaddleBackendProbeTest {
    private val readiness = """{"status":"ready","app_version":"0.12.0","lifecycle":"running","database":"ready","worker":"ready","provider":"ready","provider_check":"startup_snapshot","provider_mode":"paddleocr","auth_mode":"session"}"""
    private val capabilities = """{"provider_mode":"paddleocr","ocr_ready":true,"max_upload_bytes":3145728,"upload_media_types":["image/png","application/pdf"],"model_benchmark_status":"not_measured","supported_schemas":["hoa_don@1.0.0"],"features":{"ocr":"implemented","extraction":"implemented","persistence":"implemented"},"gemini_model":null,"gemini_error":"GEMINI_DISABLED"}"""

    private fun read(report: String = readiness, cap: String = capabilities, status: Int = 200,
        paths: MutableList<String> = mutableListOf()): BackendStatus = BackendProbe { request, _ ->
        assertEquals("GET", request.method)
        paths.add(request.path)
        when (request.path) {
            "/api/v1/readiness" -> ApiTransport.Response(status, emptyMap(), report.toByteArray())
            "/api/v1/capabilities" -> ApiTransport.Response(200, emptyMap(), cap.toByteArray())
            else -> error("Operational probe must not send another request")
        }
    }.read(CallCancellation())

    @Test fun acceptsPaddleInBothResponsesAndRetainsTheServerCapabilities() {
        val paths = mutableListOf<String>()
        val value = read(paths = paths)
        assertEquals("paddleocr", value.providerMode)
        assertTrue(value.ready); assertTrue(value.ocrReady)
        assertEquals("session", value.authMode)
        assertEquals(3145728L, value.maxUploadBytes)
        assertEquals(setOf("image/png", "application/pdf"), value.uploadMediaTypes)
        assertEquals(setOf("hoa_don@1.0.0"), value.supportedSchemas)
        assertEquals("implemented", value.features["persistence"])
        assertEquals("GEMINI_DISABLED", value.geminiError)
        assertEquals(ProviderReadiness(local = true), value.providersFor("hoa_don"))
        assertEquals(listOf("/api/v1/readiness", "/api/v1/capabilities"), paths)
    }

    @Test fun unavailablePaddleIsReportedHonestlyWithoutInventingReadinessOrSchemas() {
        val value = read(report = readiness.replace("\"status\":\"ready\"", "\"status\":\"not_ready\"")
            .replace("\"provider\":\"ready\"", "\"provider\":\"unavailable\""),
            cap = capabilities.replace("\"ocr_ready\":true", "\"ocr_ready\":false")
                .replace("[\"hoa_don@1.0.0\"]", "[]"), status = 503)
        assertEquals("paddleocr", value.providerMode)
        assertFalse(value.ready); assertFalse(value.ocrReady)
        assertTrue(value.supportedSchemas.isEmpty())
        assertEquals(ProviderReadiness(), value.providersFor("hoa_don"))
    }

    @Test fun eachResponseIndependentlyRejectsUnknownAndWrongTypedProviderModes() {
        for (raw in listOf("\"future-engine\"", "\"PaddleOCR\"", "null", "true", "3", "{}")) {
            assertThrows(IOException::class.java) { read(report = readiness.replace("\"paddleocr\"", raw)) }
            assertThrows(IOException::class.java) { read(cap = capabilities.replace("\"paddleocr\"", raw)) }
        }
    }

    @Test fun paddleDoesNotRelaxMissingDuplicateOrUnknownFields() {
        for (report in listOf(readiness.replace("\"provider_mode\":\"paddleocr\",", ""),
            readiness.replaceFirst("{", "{\"provider_mode\":\"paddleocr\","),
            readiness.replaceFirst("{", "{\"unknown\":true,"))) {
            assertThrows(IOException::class.java) { read(report = report) }
        }
        for (cap in listOf(capabilities.replace("\"provider_mode\":\"paddleocr\",", ""),
            capabilities.replace("\"ocr_ready\":true,", ""),
            capabilities.replaceFirst("{", "{\"provider_mode\":\"paddleocr\","),
            capabilities.replaceFirst("{", "{\"unknown\":true,"))) {
            assertThrows(IOException::class.java) { read(cap = cap) }
        }
    }

    @Test fun statusBooleanSchemaAndResponseBudgetsRemainStrict() {
        assertThrows(IOException::class.java) { read(status = 503) }
        for (cap in listOf(capabilities.replace("\"ocr_ready\":true", "\"ocr_ready\":\"true\""),
            capabilities.replace("[\"hoa_don@1.0.0\"]", "[true]"),
            capabilities.replace("3145728", "0"))) {
            assertThrows(IOException::class.java) { read(cap = cap) }
        }
        val atLimit = " ".repeat(65_536 - capabilities.toByteArray().size) + capabilities
        assertEquals("paddleocr", read(cap = atLimit).providerMode)
        // ApiTransport.Response already rejects >64 KiB before the parser;
        // exercise the parser's independent byte budget directly as well.
        assertThrows(IOException::class.java) {
            JsonContract.read((" " + atLimit).toByteArray()) { error("Oversized JSON reached parser") }
        }
    }
}
