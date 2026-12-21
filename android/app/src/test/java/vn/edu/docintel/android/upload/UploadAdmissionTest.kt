package vn.edu.docintel.android.upload

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider

class UploadAdmissionTest {
    private val local = BackendStatus(true, true, "session", providerMode = "tesseract",
        supportedSchemas = setOf("hoa_don@1.0.0", "don_de_nghi@1.0.0"),
        features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
    private val google = local.copy(ocrReady = false, providerMode = "unconfigured",
        supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "gemini-example", googleMetadataComplete = true)
    private fun ready(status: BackendStatus?, provider: RecognitionProvider = RecognitionProvider.LOCAL,
        type: String = "hoa_don", size: Long = 10, mime: String = "image/png") =
        UploadAdmission.ready(status, type, provider, size, mime)

    @Test fun eachProviderUsesItsOwnReadinessInsteadOfTheOtherProvidersEngine() {
        assertTrue(ready(local)); assertFalse(ready(local, RecognitionProvider.GOOGLE))
        assertTrue(ready(google, RecognitionProvider.GOOGLE)); assertFalse(ready(google))
        assertFalse(ready(local.copy(ocrReady = false)))
        assertFalse(ready(google, RecognitionProvider.GOOGLE, type = "don_de_nghi"))
    }

    @Test fun inputBoundsAndMediaTypesApplyToBothProviders() {
        for ((status, provider) in listOf(local to RecognitionProvider.LOCAL, google to RecognitionProvider.GOOGLE)) {
            assertTrue(ready(status, provider, size = status.maxUploadBytes))
            assertFalse(ready(status, provider, size = status.maxUploadBytes + 1))
            assertFalse(ready(status, provider, size = 0))
            assertFalse(ready(status, provider, size = -1))
            assertFalse(ready(status, provider, mime = "image/gif"))
            assertFalse(ready(status.copy(uploadMediaTypes = emptySet()), provider))
        }
    }

    @Test fun fixtureOfflineOrUnconfiguredGoogleNeverAdmitAnInput() {
        assertFalse(ready(null))
        for (status in listOf(google.copy(ready = false), google.copy(providerMode = "fixture"),
            google.copy(geminiModel = null), google.copy(geminiError = "GEMINI_INVALID_MODEL"),
            google.copy(authMode = "local"))) assertFalse(ready(status, RecognitionProvider.GOOGLE))
    }

    @Test fun schemaAdmissionIsSpecificToTheSelectedDocumentType() {
        assertTrue(ready(local, type = "don_de_nghi"))
        assertFalse(ready(local.copy(supportedSchemas = setOf("hoa_don@1.0.0")), type = "don_de_nghi"))
        assertFalse(ready(local, type = "unknown"))
    }
}
