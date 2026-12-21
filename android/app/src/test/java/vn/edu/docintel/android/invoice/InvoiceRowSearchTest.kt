package vn.edu.docintel.android.invoice

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceRowSearchTest {
    private fun fixture(count: Int): InvoiceSnapshot {
        val confidence = InvoiceConfidence("unknown", null, null, null, emptyMap(), emptyList())
        val rows = (0 until count).map { index ->
            InvoiceMachineRow(index.toString(16).padStart(32, '0'), mapOf(
                "product_code" to InvoiceCell("001", DocumentValue.Text("001"), "present", emptyList(), confidence),
                "product_name" to InvoiceCell("Cà phê 😀", DocumentValue.Text("Cà phê 😀"), "present", emptyList(), confidence)))
        }
        return InvoiceSnapshot(InvoiceMachine(emptyMap(), rows), null, emptyMap(), rows.mapIndexed { i, row ->
            InvoiceRow(row.rowId, i + 1, row.cells.mapValues { it.value.normalizedValue })
        }, emptyList(), emptyList(), emptyList())
    }

    @Test fun emptySingleAndMaximumRowsKeepDuplicateCodesAndOrder() {
        for (count in listOf(0, 1, 200)) {
            val base = fixture(count); val edits = InvoiceDraft.initial(base)
            val before = edits.copy()
            val matches = InvoiceRowSearch.matches(base, edits, "001")
            assertEquals(edits.rows.map { it.rowId }, matches.map { it.rowId })
            assertEquals(count, matches.size)
            assertEquals(before, edits)
            assertTrue(InvoiceRowSearch.matches(base, edits, "").isEmpty())
            assertTrue(InvoiceRowSearch.matches(base, edits, "0001").isEmpty())
        }
    }

    @Test fun unicodeNameUsesCanonicalCaseInsensitiveTextIncludingSupplementary() {
        val base = fixture(1); val edits = InvoiceDraft.initial(base)
        for (query in listOf("CÀ PHÊ", "Ca\u0300 phe\u0302", "😀"))
            assertEquals("product_name", InvoiceRowSearch.matches(base, edits, query).single().field)
        assertTrue(InvoiceRowSearch.matches(base, edits, "Ca phe").isEmpty())
    }

    @Test fun persistedAndDraftNullEmptyRestoreAddAndDeleteUseEffectiveRows() {
        val machine = fixture(2); val first = machine.rows.first().rowId
        val persisted = InvoiceDraft.change(InvoiceDraft.initial(machine), InvoiceAddress("product_code", first), InvoiceEdit("009"))
        val base = machine.copy(edits = persisted)
        assertEquals(1, InvoiceRowSearch.matches(base, InvoiceDraft.initial(base), "009").size)
        var edits = InvoiceDraft.initial(base)
        for (raw in listOf(null, "", "null")) {
            edits = InvoiceDraft.change(edits, InvoiceAddress("product_code", first), InvoiceEdit(raw))
            assertEquals(1, InvoiceRowSearch.matches(base, edits, "001").size)
            assertEquals(if (raw == "null") 1 else 0, InvoiceRowSearch.matches(base, edits, "null").size)
        }
        edits = InvoiceDraft.change(edits, InvoiceAddress("product_code", first), null)
        assertEquals(2, InvoiceRowSearch.matches(base, edits, "001").size)
        edits = InvoiceDraft.remove(edits, first)
        assertEquals(listOf(base.rows.last().rowId), InvoiceRowSearch.matches(base, edits, "001").map { it.rowId })
        edits = InvoiceDraft.add(edits)
        edits = InvoiceDraft.change(edits, InvoiceAddress("product_name", edits.rows.last().rowId), InvoiceEdit("Mới 😀"))
        assertEquals(edits.rows.last().rowId, InvoiceRowSearch.matches(base, edits, "MỚI 😀").single().rowId)
        assertEquals(2, machine.rows.size)
    }

    @Test fun draftUnicodeWhitespaceMatchesTheEffectiveBackendTextWithoutRewritingInput() {
        val base = fixture(1); val id = base.rows.single().rowId
        for (separator in listOf("\u00a0", "\u0085", "\u2028", "\u001c", "\t\n")) {
            val raw = "  Cà${separator}phê  😀 "
            val edits = InvoiceDraft.change(InvoiceDraft.initial(base), InvoiceAddress("product_name", id), InvoiceEdit(raw))
            assertEquals(id, InvoiceRowSearch.matches(base, edits, "CÀ PHÊ 😀").single().rowId)
            assertEquals(id, InvoiceRowSearch.matches(base, edits, "CÀ${separator}PHÊ").single().rowId)
            assertEquals(raw, edits.rows.single().cells.getValue("product_name").reviewedValue)
            assertTrue(InvoiceRowSearch.matches(base, edits, separator).isEmpty())
        }
    }

    @Test fun cursorWrapsByRowIdAndRecoversAfterDeletionWithoutChangingRows() {
        val base = fixture(3); val edits = InvoiceDraft.initial(base)
        val matches = InvoiceRowSearch.matches(base, edits, "001")
        var active: String? = null
        repeat(6) { index ->
            val next = InvoiceRowSearch.next(matches, active)!!
            assertEquals(edits.rows[index % 3].rowId, next.rowId); active = next.rowId
        }
        assertEquals(matches.last(), InvoiceRowSearch.next(matches, null, true))
        assertEquals(matches.last(), InvoiceRowSearch.next(matches, matches.first().rowId, true))
        val remaining = InvoiceRowSearch.matches(base, InvoiceDraft.remove(edits, active!!), "001")
        assertEquals(remaining.first(), InvoiceRowSearch.next(remaining, active))
        assertNull(InvoiceRowSearch.next(emptyList(), active))
    }
}
