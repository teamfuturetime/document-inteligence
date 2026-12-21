package vn.edu.docintel.android.recognition

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LocalEngineMappingTest {
    @Test fun eachRunPreservesItsOwnEngineVersionAndRequestedEngine() {
        val first = RunRecognition.fromWire(mapOf("metadata" to mapOf("engine" to "tesseract", "engine_version" to "5.5.0")), "succeeded")
        val second = RunRecognition.fromWire(mapOf("metadata" to mapOf("engine" to "paddleocr", "engine_version" to "3.4.0", "local_engine" to "paddleocr")), "succeeded")
        assertEquals("tesseract", first.engine); assertEquals("5.5.0", first.engineVersion)
        assertEquals("paddleocr", second.engine); assertEquals("3.4.0", second.engineVersion)
        assertEquals("paddleocr", second.requestedLocalEngine)
        assertFalse(second.toString().contains("3.4.0"))
    }
    @Test fun absentMetadataNeverInventsAnEngineOrVersion() {
        val value = RunRecognition.fromWire(emptyMap<Any, Any>(), "succeeded")
        assertNull(value.engine); assertNull(value.engineVersion); assertNull(value.requestedLocalEngine)
    }
    @Test fun metadataRetainsExistingStrictTypeAndSizeLimits() {
        for (key in listOf("engine", "engine_version", "local_engine")) {
            for (bad in listOf<Any>(true, 1L, emptyMap<String, Any>(), "", " ", "x".repeat(1025))) {
                assertThrows(IOException::class.java) { RunRecognition.fromWire(mapOf("metadata" to mapOf(key to bad)), "succeeded") }
            }
        }
    }
    @Test fun googleFallbackAndFailureMetadataRemainIndependentOfLocalMetadata() {
        val value = RunRecognition.fromWire(mapOf("metadata" to mapOf("provider" to "gemini", "model" to "fallback",
            "primary_model" to "primary", "primary_error" to "GEMINI_QUOTA", "engine" to "paddleocr")), "succeeded")
        assertTrue(value.usedGoogle); assertTrue(value.fallbackSucceeded)
        assertEquals("GEMINI_QUOTA", value.primaryError)
    }
}
