package vn.edu.docintel.android.session

import org.junit.Assert.*
import org.junit.Test

class ProviderReadinessTest {
    private val local = BackendStatus(true, true, "session", providerMode = "tesseract",
        supportedSchemas = setOf("hoa_don@1.0.0", "don_de_nghi@1.0.0"),
        features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
    private val google = local.copy(ocrReady = false, providerMode = "unconfigured",
        supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "configured-model", googleMetadataComplete = true)
    private val both = local.copy(supportedSchemas = local.supportedSchemas + "hoa_don@2.0.0",
        geminiModel = "configured-model", googleMetadataComplete = true)

    @Test fun localOnlyGoogleOnlyBothAndNeitherAreIndependent() {
        assertEquals(ProviderReadiness(local = true), local.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(google = true), google.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(true, true), both.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(), local.copy(ocrReady = false).providersFor("hoa_don"))
        assertTrue(google.providersFor("hoa_don").allows(RecognitionProvider.GOOGLE))
        assertFalse(google.providersFor("hoa_don").allows(RecognitionProvider.LOCAL))
    }

    @Test fun legacyFieldsAndSchemaVersionsKeepLocalWithoutInventingGoogle() {
        assertEquals(ProviderReadiness(local = true), local.providersFor("don_de_nghi"))
        assertEquals(ProviderReadiness(), google.providersFor("don_de_nghi"))
        assertEquals(ProviderReadiness(local = true), both.providersFor("don_de_nghi"))
        assertEquals(ProviderReadiness(), both.providersFor("unknown"))
        assertEquals(ProviderReadiness(), both.copy(supportedSchemas = emptySet()).providersFor("hoa_don"))
        assertEquals(ProviderReadiness(google = true), both.copy(supportedSchemas = setOf("hoa_don@2.0.0")).providersFor("hoa_don"))
    }

    @Test fun modelErrorsMissingModelsAndWrongSchemasNeverGrantGoogle() {
        for (status in listOf(
            google.copy(geminiModel = null), google.copy(geminiModel = ""), google.copy(geminiModel = "  \t"),
            google.copy(geminiError = "GEMINI_DISABLED"), google.copy(geminiError = "GEMINI_CONFIGURATION"),
            google.copy(geminiError = ""), google.copy(supportedSchemas = setOf("hoa_don@1.0.0")),
        )) assertEquals(ProviderReadiness(), status.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(local = true), both.copy(geminiError = "GEMINI_DISABLED").providersFor("hoa_don"))
        assertEquals(ProviderReadiness(local = true), both.copy(googleMetadataComplete = false).providersFor("hoa_don"))
        // A provider mode is never a model name, even if v2 happens to be advertised.
        assertFalse(local.copy(supportedSchemas = both.supportedSchemas).providersFor("hoa_don").google)
    }

    @Test fun notReadyFixtureAndLocalAuthBlockBothProviders() {
        for (status in listOf(both.copy(ready = false), both.copy(providerMode = "fixture"),
            both.copy(providerMode = "unknown"), both.copy(authMode = "local"))) {
            assertEquals(ProviderReadiness(), status.providersFor("hoa_don"))
        }
    }

    @Test fun sessionMustBeVerifiedOwnedConfiguredAndIdle() {
        val active = SessionUiState(configured = true, verified = true, ownerId = "a".repeat(32), backend = both)
        assertEquals(ProviderReadiness(true, true), active.providersFor("hoa_don"))
        for (state in listOf(active.copy(configured = false), active.copy(verified = false),
            active.copy(ownerId = null), active.copy(busy = true), active.copy(backend = null)) +
            SessionIssue.entries.map { active.copy(issue = it) }) {
            assertEquals(ProviderReadiness(), state.providersFor("hoa_don"))
        }
    }
}
