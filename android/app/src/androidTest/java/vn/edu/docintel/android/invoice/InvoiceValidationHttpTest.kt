package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

class InvoiceValidationHttpTest {
    @Test fun savedInvoiceErrorsBlockConfirmButCorrectedWarningsDoNot() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val initial = session.prepareDraft("VALIDATION"); val gateway = session.gateway(initial.target)
            var edits = InvoiceDraft.add(InvoiceEdits(emptyMap(), emptyList()))
            val id = edits.rows.single().rowId
            edits = InvoiceDraft.change(edits, InvoiceAddress("quantity", id), InvoiceEdit("not-a-number"))
            val invalid = gateway.saveInvoice(initial, emptyMap(), edits)
            assertFalse(invalid.valid); assertTrue(invalid.invoice!!.errors.isNotEmpty())
            assertEquals("not-a-number", invalid.invoice!!.edits!!.rows.single().cells.getValue("quantity").reviewedValue)
            val before = session.stats()
            try { gateway.confirmInvoice(invalid); fail("Invalid persisted revision must not be posted for confirmation") }
            catch (_: IllegalArgumentException) { }
            val blocked = session.stats()
            for (key in listOf("document_writes", "events", "revisions")) assertEquals(key, before.getInt(key), blocked.getInt(key))
            val corrected = InvoiceDraft.change(edits, InvoiceAddress("quantity", id), InvoiceEdit("1.5"))
            val saved = gateway.saveInvoice(invalid, emptyMap(), corrected)
            assertTrue(saved.valid); assertTrue(saved.invoice!!.errors.isEmpty())
            assertTrue("Incomplete arithmetic is a warning, not a confirmation blocker", saved.invoice!!.warnings.isNotEmpty())
            val confirmed = gateway.confirmInvoice(saved)
            assertTrue(confirmed.confirmed); assertEquals(saved.revision, confirmed.revision)
        }
    }
    @Test fun actual422DoesNotCommitRevisionOrEvent() {
        InvoiceRevisionHttpSession().use { session ->
            val initial = session.detail(); val http = ReviewHttp(session.endpoint, session.client, session.lease)
            val body = ("{\"run_id\":\"${initial.target.runId}\",\"expected_revision\":\"invalid\",\"fields\":{}}").toByteArray()
            val before = session.stats()
            try {
                http.exchange("PUT", http.uri("/api/v1/documents/${initial.target.documentId}/review"), body, CallCancellation())
                fail("Malformed request must be rejected by the actual API")
            } catch (failure: ReviewHttpException) { assertEquals(422, failure.status) }
            finally { body.fill(0) }
            val after = session.stats()
            assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
            assertEquals(before.getInt("revisions"), after.getInt("revisions"))
            assertEquals(before.getInt("events"), after.getInt("events"))
        }
    }
}
