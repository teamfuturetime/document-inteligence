package vn.edu.docintel.android.reprocess

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.BackendStatus

internal fun reprocessReady() = BackendStatus(true, true, "session", providerMode = "tesseract",
    supportedSchemas = setOf("hoa_don@1.0.0", "don_de_nghi@1.0.0"),
    features = mapOf("ocr" to "implemented", "extraction" to "implemented", "persistence" to "implemented"))
class ReprocessAdmissionTest {
    @Test fun bothSupportedSchemasCanReprocessWithoutAPickerOrUploadSizeDecision() {
        val ready = reprocessReady().copy(maxUploadBytes = 1, uploadMediaTypes = emptySet())
        assertTrue(ReprocessAdmission.ready(ready, "hoa_don")); assertTrue(ReprocessAdmission.ready(ready, "don_de_nghi"))
        assertFalse(ReprocessAdmission.ready(ready, "unknown")); assertFalse(ReprocessAdmission.ready(null, "hoa_don"))
    }
    @Test fun operationalProviderSessionAndImplementedCapabilitiesMustAllBeCurrent() {
        val ready = reprocessReady()
        for (blocked in listOf(ready.copy(ready = false), ready.copy(ocrReady = false), ready.copy(authMode = "local"),
            ready.copy(providerMode = "fixture"), ready.copy(supportedSchemas = emptySet()),
            ready.copy(features = ready.features + ("ocr" to "unavailable")), ready.copy(features = emptyMap()))) {
            assertFalse(ReprocessAdmission.ready(blocked, "hoa_don"))
            assertThrows(ReprocessNotReadyException::class.java) { ReprocessAdmission.requireReady(blocked, "hoa_don") }
        }
    }
}
