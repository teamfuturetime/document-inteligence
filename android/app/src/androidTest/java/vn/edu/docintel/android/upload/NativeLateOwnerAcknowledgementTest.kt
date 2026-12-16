package vn.edu.docintel.android.upload

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.upload.NativeRecoveryFixture.Companion.main

/** Retain a real accepted A response across cancellation and a real B login. */
class NativeLateOwnerAcknowledgementTest {
    @get:Rule val bounded = Timeout.seconds(180)

    @Test fun lateAcceptedResponseCannotRepopulateNewOwnerState() = runBlocking<Unit> {
        NativeRecoveryFixture.create().use { fixture ->
            val beforeA = fixture.count()
            val accepted = CompletableDeferred<ProductDocument>()
            val release = CompletableDeferred<Unit>()
            val settled = CompletableDeferred<Unit>()
            val uploads = AtomicInteger()
            val port = object : UploadGateway {
                override suspend fun upload(operation: UploadOperation): ProductDocument {
                    uploads.incrementAndGet()
                    val result = fixture.gateway.upload(operation)
                    return withContext(NonCancellable) {
                        accepted.complete(result)
                        try { release.await(); result } finally { settled.complete(Unit) }
                    }
                }
                override suspend fun poll(operation: UploadOperation, previous: ProductDocument) =
                    fixture.gateway.poll(operation, previous)
            }
            try {
                main { fixture.model.bind(1, 1); fixture.model.start(fixture.operation(), port) }
                val responseA = withTimeout(90_000) { accepted.await() }
                assertEquals(beforeA + 1, fixture.count())
                val ownerA = fixture.client.ownerId()
                val ownerB = fixture.login("beta").userId
                assertNotEquals(ownerA, ownerB)
                val beforeB = fixture.count()
                main { assertTrue(fixture.model.bind(2, 1)) }
                assertEquals(UploadPhase.EMPTY, fixture.state().phase)
                release.complete(Unit)
                withTimeout(10_000) { settled.await() }
                main { Unit }
                assertEquals(ownerB, fixture.client.refresh(CallCancellation()).userId)
                assertEquals(UploadPhase.EMPTY, fixture.state().phase)
                assertNull(fixture.state().result)
                assertFalse(fixture.state().canRetry)
                assertEquals(1, uploads.get())
                assertEquals(404, fixture.request("/api/v1/documents/${responseA.documentId}").status)
                assertEquals(beforeB, fixture.count())
            } finally {
                release.complete(Unit)
                main { fixture.model.clear() }
            }
        }
    }
}
