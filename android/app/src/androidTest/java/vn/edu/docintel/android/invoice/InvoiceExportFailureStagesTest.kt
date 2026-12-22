package vn.edu.docintel.android.invoice

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*

/** Real HTTP/auth/CAS/SQLite and SAF provider; explicit synthetic faults, never OCR. */
class InvoiceExportFailureStagesTest {
    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val uri = Uri.parse("content://vn.edu.docintel.android.test.export/success")
    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main.immediate) { block() }
    private suspend fun idle(model: ReviewViewModel) = withTimeout(5000) { while (main { model.state.busy }) delay(10) }
    private suspend fun arm(session: InvoiceExportHttpSession, fault: String) = withContext(Dispatchers.IO) {
        val connection = URL(session.base + "/__export287/fault").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"; connection.connectTimeout = 5000; connection.readTimeout = 5000
            connection.doOutput = true; connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("\"$fault\"".toByteArray()) }
            check(connection.responseCode == 200); connection.inputStream.close()
        } finally { connection.disconnect() }
    }
    private fun file() = resolver.openInputStream(uri)!!.use { it.readBytes() }
    private fun attempts(session: InvoiceExportHttpSession) = session.stats("/__export287/stats").getInt("export_attempts")

    @Test fun downloadAndContractFailuresNeverOpenOrTruncateDestination() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            for ((fault, reason) in listOf("download" to ExportFailureReason.TRANSPORT, "contract" to ExportFailureReason.CONTRACT)) {
                val base = session.prepareConfirmed(); val model = ReviewViewModel()
                try {
                    main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                    val sentinel = "owned synthetic pre-existing destination".toByteArray()
                    resolver.openOutputStream(uri, "wt")!!.use { it.write(sentinel) }
                    val opened = resolver.call(uri, "status", null, null)!!.getInt("opened")
                    val before = attempts(session)
                    arm(session, fault)
                    main { model.prepareExport(); model.exportTo(AndroidExportDestination(resolver, uri)) }; idle(model)
                    main {
                        assertEquals(ExportFailure(ExportPhase.DOWNLOAD, reason, true), model.state.exportFailure)
                        assertNull(model.state.exported); assertNull(model.state.notice)
                    }
                    assertEquals(opened, resolver.call(uri, "status", null, null)!!.getInt("opened"))
                    assertArrayEquals(sentinel, file())
                    main { model.reload() }; idle(model)
                    assertEquals(before + 1, attempts(session))
                } finally { arm(session, "none"); main { model.clear() } }
            }
        }
    }

    @Test fun unavailableProviderIsDestinationIoWithNoReceiptOrReplay() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed(); val model = ReviewViewModel()
            try {
                main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                val before = attempts(session)
                main {
                    model.prepareExport()
                    model.exportTo(AndroidExportDestination(resolver, Uri.parse("content://vn.edu.docintel.android.test.export/unavailable")))
                }; idle(model)
                main {
                    assertEquals(ExportFailure(ExportPhase.DESTINATION, ExportFailureReason.IO, true), model.state.exportFailure)
                    assertNull(model.state.exported); assertNull(model.state.notice)
                    model.reload()
                }; idle(model)
                assertEquals(before + 1, attempts(session))
            } finally { main { model.clear() } }
        }
    }

    @Test fun failedPostWriteVerificationPreservesExactFileWithoutSuccessOrReplay() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            for ((fault, reason) in listOf("post-download" to ExportFailureReason.TRANSPORT, "post-contract" to ExportFailureReason.CONTRACT)) {
                val base = session.prepareConfirmed(); val model = ReviewViewModel()
                try {
                    main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                    val before = attempts(session)
                    val destination = object : ExportDestination {
                        override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                            AndroidExportDestination(resolver, uri).write(bytes, verify)
                            arm(session, fault)
                        }
                    }
                    main { model.prepareExport(); model.exportTo(destination) }; idle(model)
                    main {
                        assertEquals(ExportFailure(ExportPhase.POST_WRITE_VERIFY, reason, true), model.state.exportFailure)
                        assertNull(model.state.exported); assertNull(model.state.notice)
                    }
                    assertArrayEquals(session.captured(base), file())
                    main { model.reload() }; idle(model)
                    assertEquals(before + 1, attempts(session))
                } finally { arm(session, "none"); main { model.clear() } }
            }
        }
    }

    @Test fun realRevisionChangeAfterWriteKeepsFileButRequiresComparison() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            InvoiceExportHttpSession().use { web ->
                val base = session.prepareConfirmed(); val model = ReviewViewModel()
                try {
                    main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                    val before = attempts(session)
                    val destination = object : ExportDestination {
                        override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                            AndroidExportDestination(resolver, uri).write(bytes, verify)
                            val edits = InvoiceDraft.change(InvoiceDraft.initial(requireNotNull(base.invoice)),
                                InvoiceAddress("buyer_name"), InvoiceEdit("Concurrent synthetic buyer"))
                            web.gateway(base).saveInvoice(base, emptyMap(), edits)
                        }
                    }
                    main { model.prepareExport(); model.exportTo(destination) }; idle(model)
                    main {
                        assertEquals(ExportFailure(ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.SNAPSHOT, true), model.state.exportFailure)
                        assertNotNull(model.state.comparison); assertNull(model.state.exported); assertNull(model.state.notice)
                    }
                    assertArrayEquals(session.captured(base), file())
                    assertEquals(before + 1, attempts(session))
                } finally { main { model.clear() } }
            }
        }
    }

    @Test fun expiredSessionAfterWriteRetainsOnlyScopedWarningAndExactFile() = runBlocking<Unit> {
        InvoiceExportHttpSession().use { session ->
            val base = session.prepareConfirmed(); val model = ReviewViewModel()
            var expected: ByteArray? = null
            try {
                main { model.bind("A", base.target, session.gateway(base)) }; idle(model)
                val before = attempts(session)
                val destination = object : ExportDestination {
                    override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                        AndroidExportDestination(resolver, uri).write(bytes, verify)
                        withContext(Dispatchers.IO) {
                            expected = session.captured(base)
                            session.expireSyntheticAlphaSessions()
                        }
                    }
                }
                main { model.prepareExport(); model.exportTo(destination) }; idle(model)
                main {
                    assertEquals(ReviewIssue.AUTHENTICATION, model.state.issue)
                    assertEquals(ExportFailure(ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.SESSION, true), model.exportFailureFor("A"))
                    assertNull(model.exportFailureFor("B")); assertNull(model.state.snapshot)
                    assertNull(model.state.exported); assertNull(model.state.notice)
                }
                assertNotNull(expected); assertArrayEquals(expected, file())
                assertEquals(before + 1, attempts(session))
            } finally { expected?.fill(0); main { model.clear() } }
        }
    }
}
