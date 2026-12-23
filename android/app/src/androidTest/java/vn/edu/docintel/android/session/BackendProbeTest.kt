package vn.edu.docintel.android.session

import java.io.IOException
import org.docintel.client.ApiTransport
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Test

class BackendProbeTest {
    private val readiness = """{"status":"not_ready","app_version":"0.6.0","lifecycle":"running","database":"ready","worker":"disabled","provider":"unconfigured","provider_check":"startup_snapshot","provider_mode":"unconfigured","auth_mode":"session"}"""
    private val capabilities = """{"provider_mode":"unconfigured","ocr_ready":false,"max_upload_bytes":5242880,"upload_media_types":["image/png","image/jpeg","application/pdf"],"model_benchmark_status":"not_measured","supported_schemas":["invoice"],"features":{"upload":"implemented"}}"""
    private fun probe(readyStatus: Int = 503, cap: String = capabilities, paths: MutableList<String> = mutableListOf(),
        report: String = readiness) =
        BackendProbe { request, _ ->
            assertEquals("GET", request.method)
            paths.add(request.path)
            val (status, json) = when {
                request.path.endsWith("readiness") -> readyStatus to report
                else -> 200 to cap
            }
            ApiTransport.Response(status, emptyMap(), json.toByteArray())
        }

    @Test fun notReadyIsAnHonestResultAndOnlyTwoOperationalReadsAreSent() {
        val paths = mutableListOf<String>()
        assertEquals(BackendStatus(false, false, "session", supportedSchemas = setOf("invoice"), features = mapOf("upload" to "implemented"), appVersion = "0.6.0"), probe(paths = paths).read(CallCancellation()))
        assertEquals(listOf("/api/v1/readiness", "/api/v1/capabilities"), paths)
    }

    @Test fun rejectsStatusMismatchAndCoercedCapabilityTypes() {
        assertThrows(IOException::class.java) { probe(200).read(CallCancellation()) }
        assertThrows(IOException::class.java) {
            probe(cap = capabilities.replace("\"ocr_ready\":false", "\"ocr_ready\":\"false\"")).read(CallCancellation())
        }
    }

    @Test fun acceptsVersionedCloudMetadataWithoutChangingLocalReadiness() {
        val disabled = capabilities.replaceFirst("{", """{"gemini_model":null,"gemini_error":"GEMINI_DISABLED",""")
        val configured = capabilities.replaceFirst("{", """{"gemini_model":"gemini-example","gemini_error":null,""")
        // Reprocess retains admission metadata; optional cloud keys must not erase it.
        val expected = BackendStatus(false, false, "session", supportedSchemas = setOf("invoice"),
            features = mapOf("upload" to "implemented"), appVersion = "0.6.0")
        assertEquals(expected.copy(geminiError = "GEMINI_DISABLED", googleMetadataComplete = true), probe(cap = disabled).read(CallCancellation()))
        assertEquals(expected.copy(geminiModel = "gemini-example", googleMetadataComplete = true), probe(cap = configured).read(CallCancellation()))
    }

    @Test fun rejectsMalformedOrDuplicateOptionalCapabilities() {
        for (prefix in listOf(
            """{"gemini_model":{},""",
            """{"gemini_error":null,"gemini_error":null,""",
            """{"unknown_capability":null,""",
        )) {
            assertThrows(IOException::class.java) {
                probe(cap = capabilities.replaceFirst("{", prefix)).read(CallCancellation())
            }
        }
    }

    @Test fun unauthorizedReadinessIsNotReportedAsConnected() {
        val transport = ApiTransport { _, _ -> ApiTransport.Response(401, emptyMap(), byteArrayOf()) }
        assertThrows(IOException::class.java) { BackendProbe(transport).read(CallCancellation()) }
    }

    @Test fun googleOnlyReadinessKeepsTesseractFalseAndNeverSendsInference() {
        val paths = mutableListOf<String>()
        val cap = capabilities.replace("[\"invoice\"]", "[\"hoa_don@2.0.0\"]")
            .replaceFirst("{", """{"gemini_model":"configured-model","gemini_error":null,""")
        val report = readiness.replace("\"not_ready\"", "\"ready\"")
        val status = probe(200, cap, paths, report).read(CallCancellation())
        assertFalse(status.ocrReady)
        assertEquals("configured-model", status.geminiModel)
        assertEquals(ProviderReadiness(google = true), status.providersFor("hoa_don"))
        assertEquals(listOf("/api/v1/readiness", "/api/v1/capabilities"), paths)
        assertEquals(ProviderReadiness(), probe(cap = cap).read(CallCancellation()).providersFor("hoa_don"))
    }

    @Test fun legacyCapabilitiesStillAdmitLocalAndDoNotInventAModel() {
        val cap = capabilities.replace("unconfigured", "tesseract").replace("\"ocr_ready\":false", "\"ocr_ready\":true")
            .replace("[\"invoice\"]", "[\"hoa_don@1.0.0\",\"don_de_nghi@1.0.0\"]")
            .replace("\"upload\":\"implemented\"", "\"ocr\":\"implemented\",\"extraction\":\"implemented\",\"persistence\":\"implemented\"")
        val status = probe(200, cap, report = readiness.replace("\"not_ready\"", "\"ready\"")).read(CallCancellation())
        assertNull(status.geminiModel)
        assertNull(status.geminiError)
        assertEquals(ProviderReadiness(local = true), status.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(local = true), status.providersFor("don_de_nghi"))
    }

    @Test fun partialOptionalGoogleMetadataKeepsLocalButCannotGrantGoogle() {
        val local = capabilities.replace("unconfigured", "tesseract").replace("\"ocr_ready\":false", "\"ocr_ready\":true")
            .replace("[\"invoice\"]", "[\"hoa_don@1.0.0\",\"hoa_don@2.0.0\"]")
            .replace("\"upload\":\"implemented\"", "\"ocr\":\"implemented\",\"extraction\":\"implemented\",\"persistence\":\"implemented\"")
        for (prefix in listOf("""{"gemini_model":"gemini-example",""", """{"gemini_error":null,""")) {
            val status = probe(200, local.replaceFirst("{", prefix),
                report = readiness.replace("\"not_ready\"", "\"ready\"")).read(CallCancellation())
            assertFalse(status.googleMetadataComplete)
            assertEquals(ProviderReadiness(local = true), status.providersFor("hoa_don"))
        }
    }
    @Test fun diagnosticVersionIsRetainedOnlyForBoundedKnownFormat() {
        assertEquals("0.6.0", probe().read(CallCancellation()).appVersion)
        for (raw in listOf("private-cookie", "content://private-file", "0.6.0-owner-id", "a".repeat(1000))) {
            val report = org.json.JSONObject(readiness).put("app_version", raw).toString()
            val value = probe(report = report).read(CallCancellation())
            assertNull(value.appVersion)
            assertEquals("unconfigured", value.providerMode)
        }
    }

    @Test fun sessionCapabilitiesAcrossVersionsKeepLocalAndRequireVerifiedOwnerForGoogle() {
        for (version in listOf("0.12.0", "0.13.0")) for (active in listOf(false, true)) {
            val cap = org.json.JSONObject(capabilities)
                .put("provider_mode", "tesseract").put("ocr_ready", true)
                .put("features", org.json.JSONObject("""{"ocr":"implemented","extraction":"implemented","persistence":"implemented"}"""))
                .put("supported_schemas", org.json.JSONArray("""["hoa_don@1.0.0","hoa_don@2.0.0"]"""))
                .put("gemini_model", if (active) "gemini-test" else org.json.JSONObject.NULL)
                .put("gemini_error", if (active) org.json.JSONObject.NULL else "GEMINI_DISABLED")
            val extended = version == "0.13.0" && active
            if (version == "0.13.0") {
                cap.put("gemini_models", org.json.JSONArray(if (active) """["gemini-test","gemini-backup"]""" else "[]"))
                cap.put("gemini_fallback_model", if (active) "gemini-backup" else org.json.JSONObject.NULL)
            }
            val paths = mutableListOf<String>()
            val report = org.json.JSONObject(readiness).put("app_version", version)
                .put("status", "ready").put("provider", "ready").put("provider_mode", "tesseract")
                .put("worker", "ready").toString()
            val status = probe(200, cap.toString(), paths, report).read(CallCancellation())
            assertEquals(version, status.appVersion)
            assertEquals(if (extended) listOf("gemini-test", "gemini-backup") else emptyList<String>(), status.geminiModels)
            assertEquals(if (extended) "gemini-backup" else null, status.geminiFallbackModel)
            val session = SessionUiState(configured = true, verified = true, ownerId = "A", backend = status)
            assertEquals(ProviderReadiness(local = true, google = active), session.providersFor("hoa_don"))
            assertFalse(session.copy(ownerId = null).providersFor("hoa_don").google)
            assertEquals(listOf("/api/v1/readiness", "/api/v1/capabilities"), paths)
        }
    }

    @Test fun rejectMalformedExtensionsAndDoNotTreatAllowlistAsAvailability() {
        fun read(extra: String) = probe(cap = capabilities.replaceFirst("{", "{$extra,")).read(CallCancellation())
        assertFalse(read(""""gemini_models":["gemini-test"],"gemini_fallback_model":null""").googleMetadataComplete)
        for (extra in listOf(
            """"gemini_models":null""", """"gemini_models":"one"""", """"gemini_models":[1]""",
            """"gemini_models":["x",null]""", """"gemini_fallback_model":false""",
            """"gemini_models":[],"gemini_models":[]""",
            """"gemini_fallback_model":null,"gemini_fallback_model":"x"""", """"unexpected":[]""",
        )) assertThrows(IOException::class.java) { read(extra) }
    }
}
