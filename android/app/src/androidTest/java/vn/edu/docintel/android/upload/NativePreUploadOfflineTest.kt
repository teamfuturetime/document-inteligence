package vn.edu.docintel.android.upload

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.upload.NativeRecoveryFixture.Companion.main

/** Actual per-package AVD firewall denial before admission, restored even on assertion failure. */
class NativePreUploadOfflineTest {
    @get:Rule val bounded = Timeout.seconds(180)
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
            val text = it.bufferedReader().readText().trim()
            if (text.contains("Error", true) || text.contains("Exception")) throw IOException("AVD network control failed")
            text
        }

    @Test fun networkCutBeforeUploadCreatesNoDocumentAndReconnectDoesNotRetry() = runBlocking<Unit> {
        check(Build.HARDWARE.contains("ranchu") && Build.VERSION.SDK_INT == 36) { "Dedicated API36 AVD required" }
        val packageName = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        val originalChain = shell("cmd connectivity get-chain3-enabled")
        val originalPackage = shell("cmd connectivity get-package-networking-enabled $packageName")
        val chain = when (originalChain) {
            "chain:enabled" -> "true"
            "chain:disabled" -> "false"
            else -> error("Unexpected chain state")
        }
        val allowed = when (originalPackage) {
            "$packageName:allow" -> "true"
            "$packageName:deny" -> "false"
            else -> error("Unexpected package state")
        }
        NativeRecoveryFixture.create().use { fixture ->
            val before = fixture.count()
            val attempts = AtomicInteger()
            val port = object : UploadGateway {
                override suspend fun upload(operation: UploadOperation): ProductDocument {
                    attempts.incrementAndGet()
                    return fixture.gateway.upload(operation)
                }
                override suspend fun poll(operation: UploadOperation, previous: ProductDocument) =
                    fixture.gateway.poll(operation, previous)
            }
            val operation = fixture.operation()
            try {
                shell("cmd connectivity set-chain3-enabled true")
                shell("cmd connectivity set-package-networking-enabled false $packageName")
                assertEquals("chain:enabled", shell("cmd connectivity get-chain3-enabled"))
                assertEquals("$packageName:deny", shell("cmd connectivity get-package-networking-enabled $packageName"))
                main { fixture.model.bind(1, 1); fixture.model.start(operation, port) }
                assertEquals(UploadIssue.CONNECTION_UNKNOWN, fixture.awaitPhase(UploadPhase.ERROR).issue)
                assertNull(fixture.state().result)
            } finally {
                // Restore the chain even if restoring the package rule itself fails.
                try { shell("cmd connectivity set-package-networking-enabled $allowed $packageName") }
                finally { shell("cmd connectivity set-chain3-enabled $chain") }
            }
            assertEquals(originalChain, shell("cmd connectivity get-chain3-enabled"))
            assertEquals(originalPackage, shell("cmd connectivity get-package-networking-enabled $packageName"))
            fixture.reconnectWithoutRetry()
            assertEquals(1, attempts.get())
            assertEquals(before, fixture.count())
            assertEquals(UploadPhase.ERROR, fixture.state().phase)
            main { fixture.model.retry() }
            fixture.awaitPhase(UploadPhase.SUCCEEDED)
            assertEquals(2, attempts.get())
            assertEquals(before + 1, fixture.count())
        }
    }
}
