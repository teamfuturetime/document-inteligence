package vn.edu.docintel.android.review

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ExportDestinationTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val uri = Uri.parse("content://vn.edu.docintel.android.test.export/success")
    @Test fun exactServerBytesReachChosenContentUri() = runBlocking<Unit> {
        val bytes = "{\"synthetic\":\"đối chiếu\",\"zero\":0,\"deleted\":null}".toByteArray()
        var checks = 0
        AndroidExportDestination(resolver, uri).write(bytes) { checks++ }
        assertArrayEquals(bytes, resolver.openInputStream(uri)!!.use { it.readBytes() }); assertTrue(checks >= 3)
    }
    @Test fun invalidAndDeniedDestinationsDoNotReportSuccess() = runBlocking<Unit> {
        assertThrows(IOException::class.java) { runBlocking { AndroidExportDestination(resolver, Uri.parse("file:///forbidden.json")).write(byteArrayOf(1)) {} } }
        assertThrows(SecurityException::class.java) { runBlocking { AndroidExportDestination(resolver, Uri.parse("content://vn.edu.docintel.android.test.export/denied")).write(byteArrayOf(1)) {} } }
        assertThrows(ReviewContextException::class.java) { runBlocking { AndroidExportDestination(resolver, uri).write(byteArrayOf(1)) { throw ReviewContextException() } } }
    }
    @Test fun heldProviderCannotHoldCallerPastDeadline() = runBlocking<Unit> {
        resolver.call(uri, "hold", null, null)
        val time = System.nanoTime()
        try {
            try {
                withTimeout(1000) { AndroidExportDestination(resolver, Uri.parse("content://vn.edu.docintel.android.test.export/held")).write(byteArrayOf(1)) {} }
                fail("Held provider must time out")
            } catch (_: TimeoutCancellationException) { /* expected before gate release */ }
            assertTrue(resolver.call(uri, "status", null, null)!!.getBoolean("started"))
            assertTrue((System.nanoTime() - time) / 1_000_000 < 3500)
        } finally { resolver.call(uri, "release", null, null) }
    }
}
