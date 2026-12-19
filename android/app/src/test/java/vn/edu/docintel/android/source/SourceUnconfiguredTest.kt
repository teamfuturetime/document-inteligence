package vn.edu.docintel.android.source

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.ConnectionSettings

class SourceUnconfiguredTest {
    @Test fun retainedTargetCannotConstructContextForBlankOrUnverifiedBackend() {
        val target = SourceEvidence.fromProduct(sourceProduct()).target
        for (backend in listOf("", "   ", ConnectionSettings.defaults(false).baseUrl)) {
            assertNull(sourceContextOrNull(1, backend, target, true))
        }
        assertNull(sourceContextOrNull(1, "http://127.0.0.1:8000", target, false))
        assertNull(sourceContextOrNull(1, "http://127.0.0.1:8000", null, true))
    }
    @Test fun configuredContextStillCapturesCurrentIdentityAndKeepsStrictConstructorRules() {
        val target = SourceEvidence.fromProduct(sourceProduct()).target
        val context = sourceContextOrNull(2, "http://127.0.0.1:8000", target, true)!!
        assertEquals(2L, context.ownerRevision); assertEquals(target, context.target)
        assertThrows(IllegalArgumentException::class.java) { SourceContext(2, "", target) }
    }
}
