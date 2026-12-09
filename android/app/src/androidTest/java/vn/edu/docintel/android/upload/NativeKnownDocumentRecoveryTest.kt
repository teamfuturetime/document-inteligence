package vn.edu.docintel.android.upload

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.upload.NativeRecoveryFixture.Companion.main

/** Cut actual AVD networking after a real accepted ID, before the first status GET. */
class NativeKnownDocumentRecoveryTest {
    @get:Rule val bounded = Timeout.seconds(180)
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
            it.bufferedReader().readText().trim().also { text ->
                check(!text.contains("Error", true) && !text.contains("Exception")) { "AVD network control failed" }
            }
        }

    @Test fun explicitRecoveryOfKnownDocumentUsesPollingWithoutAnotherUpload() = runBlocking<Unit> {
        NativeRecoveryFixture.create().use { fixture ->
            check(Build.HARDWARE.contains("ranchu") && Build.VERSION.SDK_INT == 36) { "Dedicated API36 AVD required" }
            val before = fixture.count()
            val uploads = AtomicInteger()
            val polls = AtomicInteger()
            val accepted = AtomicReference<ProductDocument>()
            val firstPoll = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val port = object : UploadGateway {
                override suspend fun upload(operation: UploadOperation): ProductDocument {
                    uploads.incrementAndGet()
                    return fixture.gateway.upload(operation).also {
                        assertFalse("Fixture must return the queued accepted document", it.terminal)
                        accepted.set(it)
                    }
                }
                override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument {
                    assertEquals(accepted.get().documentId, previous.documentId)
                    if (polls.incrementAndGet() == 1) {
                        firstPoll.complete(Unit)
                        release.await()
                    }
                    return fixture.gateway.poll(operation, previous)
                }
            }
            main { fixture.model.bind(1, 1); fixture.model.start(fixture.operation(), port) }
            withTimeout(90_000) { firstPoll.await() }
            assertEquals(accepted.get().documentId, fixture.state().result!!.documentId)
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
            try {
                shell("cmd connectivity set-chain3-enabled true")
                shell("cmd connectivity set-package-networking-enabled false $packageName")
                assertEquals("chain:enabled", shell("cmd connectivity get-chain3-enabled"))
                assertEquals("$packageName:deny", shell("cmd connectivity get-package-networking-enabled $packageName"))
                release.complete(Unit)
                val failed = fixture.awaitPhase(UploadPhase.ERROR)
                assertEquals(UploadIssue.CONNECTION_UNKNOWN, failed.issue)
                assertEquals(accepted.get().documentId, failed.result!!.documentId)
            } finally {
                release.complete(Unit)
                try { shell("cmd connectivity set-package-networking-enabled $allowed $packageName") }
                finally { shell("cmd connectivity set-chain3-enabled $chain") }
            }
            assertEquals(originalChain, shell("cmd connectivity get-chain3-enabled"))
            assertEquals(originalPackage, shell("cmd connectivity get-package-networking-enabled $packageName"))
            assertEquals(before + 1, fixture.count())
            fixture.reconnectWithoutRetry()
            assertEquals(1, uploads.get())
            assertEquals(1, polls.get())
            main { fixture.model.retry() }
            val recovered = fixture.awaitPhase(UploadPhase.SUCCEEDED)
            assertEquals(1, uploads.get())
            assertTrue(polls.get() >= 2)
            assertEquals(accepted.get().documentId, recovered.result!!.documentId)
            assertEquals(accepted.get().runId, recovered.result.runId)
            assertEquals(before + 1, fixture.count())
        }
    }
}
