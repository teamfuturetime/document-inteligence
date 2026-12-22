package vn.edu.docintel.android.invoice

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

/** Actual export HTTP/auth/SQLite with a controlled SAF provider failure, not actual DocumentsUI. */
class InvoiceExportIoFailureTest {
    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val uri = Uri.parse("content://vn.edu.docintel.android.test.export/success")
    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main.immediate) { block() }
    private suspend fun idle(model: ReviewViewModel) = withTimeout(5000) { while (main { model.state.busy }) delay(10) }

    @Test fun deniedProviderCannotReportSuccessOrReplayAfterManualReload() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed(); val model = ReviewViewModel()
            try {
                main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                val before = session.stats(); val counts = session.stats("/__invoice219/stats")
                main {
                    model.prepareExport()
                    model.exportTo(AndroidExportDestination(resolver, Uri.parse("content://vn.edu.docintel.android.test.export/denied")))
                }; idle(model)
                main {
                    assertNull(model.state.exported); assertNull(model.state.notice)
                    assertEquals(ReviewIssue.CONNECTION, model.state.issue); assertFalse(model.hasPendingExport)
                    assertEquals(ExportFailure(ExportPhase.DESTINATION, ExportFailureReason.PERMISSION, true), model.state.exportFailure)
                    assertTrue(model.state.canExport)
                    model.reload()
                }; idle(model)
                assertEquals(counts.getInt("export_gets") + 1, session.stats("/__invoice219/stats").getInt("export_gets"))
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
                assertEquals(before.getInt("events") + 1, after.getInt("events"))
            } finally { main { model.clear() } }
        }
    }
    @Test fun timedOutProviderClosesItsLateDescriptorAndCannotWriteAfterRelease() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed(); val model = ReviewViewModel(timeoutMillis = 3000)
            try {
                main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                val before = session.stats(); val counts = session.stats("/__invoice219/stats")
                resolver.call(uri, "hold", null, null)
                val openedBefore = resolver.call(uri, "status", null, null)!!.getInt("opened")
                main { model.prepareExport(); model.exportTo(AndroidExportDestination(resolver, Uri.parse("content://vn.edu.docintel.android.test.export/held"))) }
                idle(model)
                assertTrue(resolver.call(uri, "status", null, null)!!.getBoolean("started"))
                main {
                    assertNull(model.state.exported); assertNull(model.state.notice)
                    assertEquals(ReviewIssue.CONNECTION, model.state.issue); assertFalse(model.hasPendingExport)
                }
                main { assertEquals(ExportFailure(ExportPhase.DESTINATION, ExportFailureReason.DEADLINE, true), model.state.exportFailure) }
                resolver.call(uri, "release", null, null)
                withTimeout(5000) {
                    while (resolver.call(uri, "status", null, null)!!.let {
                        it.getInt("opened") <= openedBefore || it.getInt("opened") != it.getInt("closed")
                    }) delay(10)
                }
                val bytes = resolver.openInputStream(uri)!!.use { it.readBytes() }
                assertEquals("Late open may create/truncate an empty destination, but must write no JSON or wiped buffer", 0, bytes.size)
                main { model.reload() }; idle(model)
                assertEquals(counts.getInt("export_gets") + 1, session.stats("/__invoice219/stats").getInt("export_gets"))
                val after = session.stats()
                for (key in listOf("documents", "runs", "revisions", "document_writes")) assertEquals(key, before.getInt(key), after.getInt(key))
            } finally { resolver.call(uri, "release", null, null); main { model.clear() } }
        }
    }
}
