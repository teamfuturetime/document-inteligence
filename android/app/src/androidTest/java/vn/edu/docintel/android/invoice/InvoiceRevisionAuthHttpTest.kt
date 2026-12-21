package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewHttpException

class InvoiceRevisionAuthHttpTest {
    @Test fun anotherOwnerCannotReadSaveOrConfirmTheInvoice() = runBlocking {
        InvoiceRevisionHttpSession().use { owner -> InvoiceRevisionHttpSession("beta").use { foreign ->
            val base = owner.prepareDraft("OWNERSHIP")
            val gateway = foreign.gateway(base.target)
            val edits = InvoiceDraft.change(InvoiceDraft.initial(base.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit("Foreign"))
            val before = owner.stats()
            for (action in listOf<suspend () -> Unit>({ gateway.load(); Unit },
                { gateway.saveInvoice(base, emptyMap(), edits); Unit }, { gateway.confirmInvoice(base); Unit })) {
                try { action(); fail("Foreign invoice must remain unavailable") }
                catch (failure: ReviewHttpException) { assertEquals(404, failure.status) }
            }
            val after = owner.stats()
            assertEquals(before.getInt("document_writes") + 2, after.getInt("document_writes"))
            assertEquals(before.getInt("revisions"), after.getInt("revisions"))
            assertEquals(before.getInt("events"), after.getInt("events"))
            assertEquals(base, owner.detail())
        } }
    }
    @Test fun staleLeaseRejectsBothTypedWritesBeforeAnyHttpAttempt() = runBlocking {
        InvoiceRevisionHttpSession().use { session ->
            val base = session.prepareDraft("STALE"); val gateway = session.gateway(base.target)
            val edits = InvoiceDraft.change(InvoiceDraft.initial(base.invoice!!), InvoiceAddress("buyer_name"), InvoiceEdit("Stale"))
            session.close()
            val before = session.stats()
            for (action in listOf<suspend () -> Unit>({ gateway.saveInvoice(base, emptyMap(), edits); Unit }, { gateway.confirmInvoice(base); Unit })) {
                try { action(); fail("Stale session cannot authorize a typed write") }
                catch (_: SessionClient.StaleSessionException) { }
            }
            val after = session.stats()
            for (key in listOf("document_writes", "events", "revisions")) assertEquals(key, before.getInt(key), after.getInt(key))
        }
    }
}
