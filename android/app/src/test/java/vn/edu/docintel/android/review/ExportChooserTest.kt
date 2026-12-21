package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test

class ExportChooserTest {
    @Test fun oneExplicitRequestCanLaunchAndDeliverOnlyOnce() {
        val chooser = ExportChooser()
        val request = requireNotNull(chooser.begin("document.json"))
        assertNull(chooser.begin("duplicate.json"))
        assertFalse(chooser.launch("stale"))
        assertTrue(chooser.launch(request.id))
        assertFalse(chooser.launch(request.id))
        assertFalse(chooser.consume("stale"))
        assertEquals(request.id, chooser.pending?.id)
        assertTrue(chooser.consume(request.id))
        assertFalse(chooser.consume(request.id))
        assertNull(chooser.pending)
    }
    @Test fun contextInvalidationDropsUnlaunchedRequestsAndRedactsOpenOnes() {
        val chooser = ExportChooser()
        chooser.begin("old-owner.json"); chooser.invalidate()
        assertNull(chooser.pending)
        val request = requireNotNull(chooser.begin("owner-a.json"))
        assertTrue(chooser.launch(request.id))
        chooser.invalidate()
        assertEquals(request.id, chooser.pending?.id)
        assertNull(chooser.pending?.filename)
        assertFalse(chooser.launch(request.id))
        assertNull(chooser.begin("owner-b.json"))
        assertTrue(chooser.consume(request.id))
        val next = requireNotNull(chooser.begin("owner-b.json"))
        assertNotEquals(request.id, next.id)
        assertFalse(chooser.consume(request.id))
        assertEquals(next.id, chooser.pending?.id)
    }
    @Test fun requestDiagnosticNeverIncludesFileOrIdentity() {
        val request = ExportRequest("sensitive-id", "sensitive-document.json")
        assertFalse(request.toString().contains("sensitive"))
    }
}
