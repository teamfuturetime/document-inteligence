package vn.edu.docintel.android.recognition

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class RunRecognitionTest {
    private val direct=mapOf("provider" to "gemini","model" to "controlled-primary")
    private val fallback=direct+mapOf("model" to "controlled-fallback","primary_model" to "controlled-primary","primary_error" to "GEMINI_QUOTA")
    @Test fun actualAndPrimaryModelAreIndependentAndFallbackSuccessRequiresSuccessfulRun() {
        val direct=RunRecognition.fromWire(mapOf("metadata" to direct),"succeeded")
        assertEquals("controlled-primary",direct.model);assertFalse(direct.fallbackSucceeded)
        val ok=RunRecognition.fromWire(mapOf("metadata" to fallback),"succeeded")
        assertTrue(ok.fallbackSucceeded);assertEquals("GEMINI_QUOTA",ok.primaryError)
        for(status in listOf("queued","running","failed","unavailable")) {
            assertFalse(RunRecognition.fromWire(mapOf("metadata" to fallback,"error_code" to "GEMINI_TIMEOUT"),status).fallbackSucceeded)
        }
    }
    @Test fun categoriesDistinguishKeyQuotaTimeoutResponseBlockingAndConfiguration() {
        val cases=mapOf("GEMINI_AUTH" to RecognitionFailure.KEY,"GEMINI_MISSING_KEY" to RecognitionFailure.KEY,
            "GEMINI_QUOTA" to RecognitionFailure.QUOTA,"GEMINI_TIMEOUT" to RecognitionFailure.TIMEOUT,
            "GEMINI_INVALID_RESPONSE" to RecognitionFailure.RESPONSE,"GEMINI_TRUNCATED" to RecognitionFailure.RESPONSE,
            "GEMINI_BLOCKED" to RecognitionFailure.BLOCKED,"GEMINI_CONFIG_CHANGED" to RecognitionFailure.CONFIG_CHANGED,
            "GEMINI_INVALID_MODEL" to RecognitionFailure.CONFIGURATION,"GEMINI_NETWORK" to RecognitionFailure.NETWORK,
            "GEMINI_MODEL_UNAVAILABLE" to RecognitionFailure.UNAVAILABLE,"future-code" to RecognitionFailure.OTHER)
        for((code,expected) in cases) assertEquals(expected,RunRecognition.classify(code))
        assertNull(RunRecognition.classify(null))
    }
    @Test fun missingMetadataNeverInventsProviderModelCostOrSuccess() {
        val value=RunRecognition.fromWire(emptyMap<Any,Any>(),"failed")
        assertNull(value.provider);assertNull(value.model);assertNull(value.primaryModel);assertNull(value.primaryError)
        assertFalse(value.usedGoogle);assertFalse(value.fallbackSucceeded)
    }
    @Test fun wrongMetadataTypesFailAndUnknownMetadataIsDiscardedFromTypedView() {
        for(bad in listOf(mapOf("metadata" to true),mapOf("metadata" to mapOf("model" to 1L)),mapOf("error_code" to false))) {
            assertThrows(IOException::class.java) { RunRecognition.fromWire(bad,"failed") }
        }
        val value=RunRecognition.fromWire(mapOf("metadata" to (direct+mapOf("private" to "PRIVATE-KEY"))),"succeeded")
        assertFalse(value.toString().contains("PRIVATE"));assertFalse(value.toString().contains("controlled-primary"))
    }
}
