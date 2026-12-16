package vn.edu.docintel.android.upload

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
    @Test fun networkCutBeforeUploadCreatesNoDocumentAndReconnectDoesNotRetry() = runBlocking<Unit> {
        val network = EmulatorNetworkCut()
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
                network.block()
                main { fixture.model.bind(1, 1); fixture.model.start(operation, port) }
                assertEquals(UploadIssue.CONNECTION_UNKNOWN, fixture.awaitPhase(UploadPhase.ERROR).issue)
                assertNull(fixture.state().result)
            } finally {
                network.close()
            }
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
