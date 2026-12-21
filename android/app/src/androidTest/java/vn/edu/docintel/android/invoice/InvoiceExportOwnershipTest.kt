package vn.edu.docintel.android.invoice

import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

class InvoiceExportOwnershipTest {
    @Test fun aForeignConfirmedSnapshotCannotReachTheExportEndpointUnderAnotherOwnersLease() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { owner -> InvoiceExportHttpSession("beta").use { foreign ->
            val base = owner.prepareConfirmed(); val before = owner.stats(); val counts = owner.stats("/__invoice219/stats")
            try { foreign.gateway(base).export(base).also { it.fill(0) }; fail("Foreign snapshot cannot export") }
            catch (rejected: ReviewHttpException) { assertEquals(404, rejected.status) }
            val own = foreign.read("/api/v1/documents/" + "b".repeat(32))
            try { assertEquals("b".repeat(32), JSONObject(String(own, Charsets.UTF_8)).getString("document_id")) }
            finally { own.fill(0) }
            val after = owner.stats(); val afterCounts = owner.stats("/__invoice219/stats")
            for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            assertEquals(counts.getInt("export_gets"), afterCounts.getInt("export_gets"))
            assertEquals(counts.getInt("detail_gets") + 2, afterCounts.getInt("detail_gets"))
        } }
    }
    @Test fun reloginAsTheSameOwnerStillRejectsTheOldGatewaysLeaseBeforeAnyRequest() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { app ->
            val base = app.prepareConfirmed(); val old = app.gateway(base)
            val before = app.stats(); val counts = app.stats("/__invoice219/stats")
            app.client.logout(CallCancellation())
            app.client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            try {
                try { old.export(base).also { it.fill(0) }; fail("Old lease must not survive same-owner login") }
                catch (_: SessionClient.StaleSessionException) { }
                assertEquals(counts.getInt("detail_gets"), app.stats("/__invoice219/stats").getInt("detail_gets"))
                val fresh = AndroidReviewGateway(app.endpoint, app.client, app.client.lease(), base.target)
                assertEquals(base.revision, fresh.load().revision)
                val after = app.stats()
                for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(counts.getInt("export_gets"), app.stats("/__invoice219/stats").getInt("export_gets"))
            } finally { app.client.logout(CallCancellation()) }
        }
    }
}
