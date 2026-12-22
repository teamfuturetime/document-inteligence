package vn.edu.docintel.android.invoice

import kotlinx.coroutines.*
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

/** Controlled response timing over actual TCP/auth/SQLite, not a gateway double or OCR. */
class InvoiceExportResponseRaceTest {
    private suspend fun awaitHeld(session: InvoiceExportHttpSession) = withTimeout(5000) {
        while (!session.held()) delay(10)
    }
    @Test fun webSaveWhileExportResponseIsHeldRejectsBytesBeforeAnyDestinationCanOpen() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { app -> InvoiceExportHttpSession().use { web ->
            val base = app.prepareConfirmed()
            val before = app.stats(); val counts = app.stats("/__invoice219/stats")
            app.hold("arm")
            val pending = async { runCatching { app.gateway(base).export(base) } }
            try {
                awaitHeld(app); assertTrue(pending.isActive)
                val edited = InvoiceDraft.change(InvoiceDraft.initial(requireNotNull(base.invoice)), InvoiceAddress("buyer_name"), InvoiceEdit("Web revision during export"))
                val saved = web.gateway(base).saveInvoice(base, emptyMap(), edited)
                assertEquals(base.revision + 1, saved.revision)
                app.hold("release")
                val result = pending.await()
                result.getOrNull()?.fill(0)
                assertTrue(result.exceptionOrNull() is ReviewHttpException)
                assertEquals(409, (result.exceptionOrNull() as ReviewHttpException).status)
                val after = app.stats(); val afterCounts = app.stats("/__invoice219/stats")
                assertEquals(counts.getInt("export_gets") + 1, afterCounts.getInt("export_gets"))
                assertEquals(counts.getInt("detail_gets") + 2, afterCounts.getInt("detail_gets"))
                assertEquals(before.getInt("revisions") + 1, after.getInt("revisions"))
                assertEquals(before.getInt("document_writes") + 1, after.getInt("document_writes"))
                assertEquals(base.revision + 1, app.detail().revision)
                assertEquals(counts.getInt("export_gets") + 1, app.stats("/__invoice219/stats").getInt("export_gets"))
            } finally { app.hold("release"); pending.cancelAndJoin() }
        } }
    }
    @Test fun changingOwnerWhileResponseIsHeldInvalidatesTheOriginalSessionLease() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { app -> InvoiceExportHttpSession().use { control ->
            val base = app.prepareConfirmed(); val before = control.stats()
            control.hold("arm")
            val pending = async { runCatching { app.gateway(base).export(base) } }
            try {
                awaitHeld(control)
                app.client.login("beta", "synthetic-passphrase-96".toCharArray(), CallCancellation())
                control.hold("release")
                val result = pending.await(); result.getOrNull()?.fill(0)
                assertTrue("Old owner's response must be rejected by its actual lease", result.exceptionOrNull() is SessionClient.StaleSessionException)
                InvoiceExportHttpSession("beta").use { foreign ->
                    assertEquals(404, assertThrows(ReviewHttpException::class.java) { foreign.detail() }.status)
                }
                val after = control.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            } finally {
                control.hold("release"); pending.cancelAndJoin()
                app.client.logout(CallCancellation())
            }
        } }
    }
    @Test fun cancellationReturnsBeforeHeldWriterReleaseAndManualGetDoesNotReplayExport() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { app ->
            val base = app.prepareConfirmed(); val before = app.stats(); val counts = app.stats("/__invoice219/stats")
            app.hold("arm")
            val pending = async { app.gateway(base).export(base) }
            try {
                awaitHeld(app)
                withTimeout(1500) { pending.cancelAndJoin() }
                assertTrue("Cancellation must complete while server response is still held", app.held())
                assertEquals(base.revision, app.gateway(base).load().revision)
                assertEquals(counts.getInt("export_gets") + 1, app.stats("/__invoice219/stats").getInt("export_gets"))
                val after = app.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                // The server already generated this artifact before the held response.
                // Its receipt does not mean that Android delivered a file to the user.
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { app.hold("release"); pending.cancelAndJoin() }
        }
    }
    @Test fun session401AfterHeldResponseClearsTheLeaseAndNeverReturnsArtifactBytes() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { app -> InvoiceExportHttpSession().use { control ->
            val base = app.prepareConfirmed(); val before = app.stats(); val counts = app.stats("/__invoice219/stats")
            control.hold("arm")
            val pending = async { runCatching { app.gateway(base).export(base) } }
            try {
                awaitHeld(control)
                control.expireSyntheticAlphaSessions()
                // An independent fresh test session releases the gate. It cannot
                // restore the app's expired cookie or the gateway's old lease.
                InvoiceExportHttpSession().use { fresh -> fresh.hold("release") }
                val result = pending.await(); result.getOrNull()?.fill(0)
                assertTrue(result.exceptionOrNull() is SessionClient.StatusException)
                assertEquals(401, (result.exceptionOrNull() as SessionClient.StatusException).status)
                val afterCount = app.stats("/__invoice219/stats")
                assertEquals(counts.getInt("export_gets") + 1, afterCount.getInt("export_gets"))
                assertEquals(counts.getInt("detail_gets") + 2, afterCount.getInt("detail_gets"))
                assertThrows(SessionClient.StaleSessionException::class.java) { runBlocking { app.gateway(base).load() } }
                assertEquals(afterCount.getInt("detail_gets"), app.stats("/__invoice219/stats").getInt("detail_gets"))
                val after = app.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            } finally {
                InvoiceExportHttpSession().use { fresh -> fresh.hold("release") }
                pending.cancelAndJoin()
            }
        } }
    }
}
