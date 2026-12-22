package vn.edu.docintel.android.recognition

import org.junit.Assert.*
import org.junit.Test

class LocalEnginePolicyTest {
    private fun run(status: String, vararg metadata: Pair<String, String>) = RunRecognition.fromWire(mapOf("metadata" to mapOf(*metadata)), status)
    @Test fun historicalIdentityDoesNotConsultOrChangeWithTheCurrentProfile() {
        val old = run("succeeded", "engine" to "tesseract", "engine_version" to "5.5.0")
        for (profile in listOf("paddleocr", "fixture", "unconfigured", "tesseract")) {
            LocalEngine.fromMetadata(profile)
            assertEquals(LocalEngine.TESSERACT, old.recordedLocalEngine)
            assertEquals("5.5.0", old.engineVersion)
        }
    }
    @Test fun queuedAndRunningNeverClaimExecutionEvenWhenEngineIsPresent() {
        for (status in listOf("queued", "running")) {
            val value = run(status, "engine" to "tesseract", "local_engine" to "paddleocr", "engine_version" to "not-executed")
            assertNull(value.recordedLocalEngine); assertEquals(LocalEngine.PADDLEOCR, value.requestedEngine)
        }
    }
    @Test fun missingAndUnknownEnginesDoNotInferTesseractFromVersionOrRequestedEngine() {
        for (metadata in listOf(emptyArray(), arrayOf("engine_version" to "5.5.0"), arrayOf("local_engine" to "paddleocr"), arrayOf("engine" to "future"))) {
            assertEquals(LocalEngine.UNKNOWN, run("succeeded", *metadata).recordedLocalEngine)
        }
        assertEquals(LocalEngine.UNKNOWN, LocalEngine.fromMetadata("PaddleOCR"))
    }
    @Test fun failedExecutionIsNotFallbackSuccessAndGoogleNeverGetsALocalLabel() {
        val failed = run("failed", "engine" to "paddleocr")
        assertEquals(LocalEngine.PADDLEOCR, failed.recordedLocalEngine); assertFalse(failed.fallbackSucceeded)
        val google = run("succeeded", "provider" to "gemini", "engine" to "paddleocr", "local_engine" to "tesseract")
        assertNull(google.recordedLocalEngine); assertNull(google.requestedEngine)
    }
}
