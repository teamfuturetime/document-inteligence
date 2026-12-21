package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class InvoiceRevisionUnicodeHttpTest {
    @Test fun supplementaryBoundaryRoundtripsAndOverflowNeverReachesHttp() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val original = session.detail(); val gateway = session.gateway(original.target)
            val text = "\uD840\uDC00".repeat(2048)
            val edits = InvoiceDraft.change(InvoiceDraft.initial(original.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit(text))
            val saved = gateway.saveInvoice(original, emptyMap(), edits)
            assertEquals(text, saved.invoice!!.edits!!.header.getValue("buyer_name").reviewedValue)
            val before = session.stats()
            val invalid = edits.copy(header = edits.header + ("buyer_name" to InvoiceEdit(text + "A")))
            try { gateway.saveInvoice(saved, emptyMap(), invalid); fail("2049 code points must fail before transport") }
            catch (_: IllegalArgumentException) { }
            val after = session.stats()
            for (key in listOf("document_writes", "revisions", "events")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertEquals(saved, gateway.load())
        }
    }
}
