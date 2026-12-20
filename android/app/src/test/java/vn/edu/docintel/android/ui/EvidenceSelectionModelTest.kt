package vn.edu.docintel.android.ui

import org.junit.Assert.*
import org.junit.Test

class EvidenceSelectionModelTest {
    @Test fun everyIdentityChangeAndSessionInvalidationRejectPreviousCallbacks() {
        for (changed in listOf("owner", "backend", "document", "run", "input")) {
            val model = EvidenceSelectionModel()
            val original = "owner:backend:document:run:input"
            model.bind(original)
            assertTrue(model.select(original, "invoice:row:quantity"))
            val next = "$original:$changed-changed"
            model.bind(next)
            assertNull(model.current(next))
            assertFalse(model.select(original, "stale"))
            assertTrue(model.select(next, "current"))
            model.bind(null)
            assertFalse(model.select(next, "expired"))
            model.bind(next)
            assertNull(model.current(next))
        }
    }
    @Test fun rebindingSameContextKeepsSelectionButOldCallbacksCannotUpdateNewContext() {
        val selection = EvidenceSelectionModel()
        selection.bind("old")
        assertTrue(selection.select("old", "field"))
        selection.bind("old")
        assertEquals("field", selection.current("old"))
        assertNull(selection.current("new"))
        selection.bind("new")
        assertFalse(selection.select("old", "stale"))
        selection.toggle("old")
        assertTrue(selection.visible)
        assertNull(selection.current("new"))
        assertTrue(selection.select("new", "replacement"))
        selection.toggle("new")
        assertFalse(selection.visible)
        selection.bind(null)
        assertNull(selection.current("new"))
    }
}
