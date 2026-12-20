package vn.edu.docintel.android.source

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewTarget

class EvidenceIndexTest {
    @Test fun sharedSpanUsesActiveFieldOrDefinitionOrderAndUnlinkedSpansAreHidden() {
        val frame = SourceFrame(100, 200)
        val target = SourceTarget(ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"), frame)
        val box = frame.box(10.0, 20.0, 30.0, 40.0)
        val spans = listOf("shared", "second", "unlinked").associateWith { SourceSpan(it, box) }
        val fields = listOf(
            SourceFieldEvidence("first", "First", listOf("shared", "second")),
            SourceFieldEvidence("other", "Other", listOf("shared")),
            SourceFieldEvidence("empty", "Empty", emptyList()),
        ).associateBy { it.id }
        val index = EvidenceIndex(SourceEvidence(target, spans, fields))
        assertEquals(listOf("shared", "second"), index.spans.map { it.id })
        assertEquals("first", index.fieldFor("shared", null))
        assertEquals("other", index.fieldFor("shared", "other"))
        assertEquals("first", index.fieldFor("shared", "empty"))
        assertNull(index.fieldFor("unlinked", "other"))
        assertTrue(index.fields.last().spanIds.isEmpty())
    }
}
