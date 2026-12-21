package vn.edu.docintel.android.session

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.reprocess.ReprocessAdmission
import vn.edu.docintel.android.upload.UploadAdmission

class PaddleAdmissionTest {
    private val features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" }
    private val paddle = BackendStatus(true, true, "session", providerMode = "paddleocr",
        supportedSchemas = setOf("hoa_don@1.0.0"), features = features)
    private fun upload(status: BackendStatus?, type: String = "hoa_don", size: Long = 10,
        mime: String = "image/png", provider: RecognitionProvider = RecognitionProvider.LOCAL) =
        UploadAdmission.ready(status, type, provider, size, mime)
    private fun assertLocal(expected: Boolean, status: BackendStatus, type: String = "hoa_don") {
        assertEquals("availability ${status.providerMode}/$type", expected, status.providersFor(type).local)
        assertEquals("upload ${status.providerMode}/$type", expected, upload(status, type))
        assertEquals("reprocess ${status.providerMode}/$type", expected, ReprocessAdmission.ready(status, type))
    }

    @Test fun paddleInvoiceRequiresTheExactSupportedSchemaAndImplementedFeatures() {
        assertLocal(true, paddle)
        for (schemas in listOf(emptySet(), setOf("hoa_don@2.0.0"), setOf("hoa_don@1.0.1"),
            setOf("hoa_don"), setOf("HOA_DON@1.0.0"), setOf("hoa_don@1.0.0 "))) {
            assertLocal(false, paddle.copy(supportedSchemas = schemas))
        }
        for (feature in features.keys) {
            assertLocal(false, paddle.copy(features = features - feature))
            for (state in listOf("fixture", "planned", "unavailable", "IMPLEMENTED", "")) {
                assertLocal(false, paddle.copy(features = features + (feature to state)))
            }
        }
        assertLocal(false, paddle.copy(features = emptyMap()))
    }

    @Test fun paddleNeverOpensTheBackendUnsupportedApplicationType() {
        assertLocal(false, paddle, "don_de_nghi")
        // DocumentService.route is invoice-only even if a malformed snapshot advertises more.
        assertLocal(false, paddle.copy(supportedSchemas = paddle.supportedSchemas + "don_de_nghi@1.0.0"), "don_de_nghi")
        assertLocal(false, paddle, "unknown")
    }

    @Test fun bothLocalEnginesUseTheSameOperationalAndFeatureGates() {
        for (mode in listOf("tesseract", "paddleocr")) {
            val active = paddle.copy(providerMode = mode)
            assertLocal(true, active)
            for (blocked in listOf(active.copy(ready = false), active.copy(ocrReady = false),
                active.copy(authMode = "local"), active.copy(authMode = "unknown"),
                active.copy(features = emptyMap()))) assertLocal(false, blocked)
        }
        assertLocal(true, paddle.copy(providerMode = "tesseract", supportedSchemas = setOf("don_de_nghi@1.0.0")), "don_de_nghi")
        for (mode in listOf("unconfigured", "fixture", "unknown", "PaddleOCR", "paddleocr ", "")) {
            assertLocal(false, paddle.copy(providerMode = mode))
        }
        assertFalse(upload(null))
        assertFalse(ReprocessAdmission.ready(null, "hoa_don"))
    }

    @Test fun onlyNewUploadUsesInputSizeAndMediaAdmission() {
        assertTrue(upload(paddle, size = paddle.maxUploadBytes))
        for (size in listOf(-1L, 0L, paddle.maxUploadBytes + 1)) assertFalse(upload(paddle, size = size))
        for (mime in listOf("image/gif", "IMAGE/PNG", "image/png ", "")) assertFalse(upload(paddle, mime = mime))
        val persisted = paddle.copy(maxUploadBytes = 1, uploadMediaTypes = emptySet())
        assertFalse(upload(persisted))
        assertTrue(persisted.providersFor("hoa_don").local)
        assertTrue(ReprocessAdmission.ready(persisted, "hoa_don"))
    }

    @Test fun publicPaddleCapabilitiesCannotGrantAnUnverifiedSession() {
        val active = SessionUiState(configured = true, verified = true, ownerId = "a".repeat(32), backend = paddle)
        assertEquals(ProviderReadiness(local = true), active.providersFor("hoa_don"))
        for (blocked in listOf(active.copy(configured = false), active.copy(verified = false),
            active.copy(ownerId = null), active.copy(busy = true), active.copy(backend = null)) +
            SessionIssue.entries.map { active.copy(issue = it) }) {
            assertEquals(ProviderReadiness(), blocked.providersFor("hoa_don"))
        }
    }

    @Test fun googleAndLocalNeverSubstituteForEachOtherAcrossProfileChanges() {
        val both = paddle.copy(supportedSchemas = paddle.supportedSchemas + "hoa_don@2.0.0",
            geminiModel = "controlled-model", googleMetadataComplete = true)
        assertEquals(ProviderReadiness(true, true), both.providersFor("hoa_don"))
        assertTrue(upload(both, provider = RecognitionProvider.GOOGLE))
        assertTrue(ReprocessAdmission.ready(both, "hoa_don", RecognitionProvider.GOOGLE))
        val googleOnly = both.copy(providerMode = "unconfigured", ocrReady = false,
            features = features - "ocr")
        assertEquals(ProviderReadiness(google = true), googleOnly.providersFor("hoa_don"))
        assertFalse(upload(googleOnly))
        assertFalse(ReprocessAdmission.ready(googleOnly, "hoa_don"))
        for (blockedGoogle in listOf(both.copy(geminiModel = null), both.copy(geminiError = "GEMINI_DISABLED"),
            both.copy(googleMetadataComplete = false))) {
            assertLocal(true, blockedGoogle)
            assertFalse(upload(blockedGoogle, provider = RecognitionProvider.GOOGLE))
            assertFalse(ReprocessAdmission.ready(blockedGoogle, "hoa_don", RecognitionProvider.GOOGLE))
        }
        for (mode in listOf("fixture", "unknown")) {
            assertEquals(ProviderReadiness(), both.copy(providerMode = mode).providersFor("hoa_don"))
        }
    }
}
