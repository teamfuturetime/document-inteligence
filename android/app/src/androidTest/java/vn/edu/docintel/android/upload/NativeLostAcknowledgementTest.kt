package vn.edu.docintel.android.upload

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import vn.edu.docintel.android.upload.NativeRecoveryFixture.Companion.main

/** Real raw POST/202/backend commit, then an explicit test-only drop before ViewModel delivery. */
class NativeLostAcknowledgementTest {
    @get:Rule val bounded = Timeout.seconds(180)

    @Test fun acceptedResponseLostBeforeDeliveryRequiresExplicitSameOperationRetry() = runBlocking<Unit> {
        NativeRecoveryFixture.create().use { fixture ->
            val before = fixture.count()
            val original = fixture.operation()
            val posts = AtomicInteger()
            val polls = AtomicInteger()
            val accepted = AtomicReference<ProductDocument>()
            val port = object : UploadGateway {
                override suspend fun upload(operation: UploadOperation): ProductDocument {
                    assertSame(original, operation)
                    val result = fixture.gateway.upload(operation)
                    if (posts.incrementAndGet() == 1) {
                        accepted.set(result)
                        throw IOException("Controlled drop after real accepted response")
                    }
                    assertEquals(accepted.get().documentId, result.documentId)
                    assertEquals(accepted.get().runId, result.runId)
                    return result
                }
                override suspend fun poll(operation: UploadOperation, previous: ProductDocument): ProductDocument {
                    polls.incrementAndGet()
                    return fixture.gateway.poll(operation, previous)
                }
            }
            main { fixture.model.bind(1, 1); fixture.model.start(original, port) }
            val failed = fixture.awaitPhase(UploadPhase.ERROR)
            assertEquals(UploadIssue.CONNECTION_UNKNOWN, failed.issue)
            assertTrue(failed.canRetry)
            assertNull(failed.result) // The observer must not inject its known ID back into the app.
            assertNotNull(accepted.get())
            assertEquals(before + 1, fixture.count())
            fixture.reconnectWithoutRetry()
            assertEquals(1, posts.get())
            assertEquals(0, polls.get())
            assertEquals(before + 1, fixture.count())
            main { fixture.model.retry() }
            val recovered = fixture.awaitPhase(UploadPhase.SUCCEEDED)
            assertEquals(2, posts.get())
            assertEquals(accepted.get().documentId, recovered.result!!.documentId)
            assertEquals(accepted.get().runId, recovered.result.runId)
            assertEquals(before + 1, fixture.count())
        }
    }
}
