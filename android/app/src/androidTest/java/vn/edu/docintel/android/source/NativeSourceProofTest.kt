package vn.edu.docintel.android.source

import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.ProductHttp

/** Real Android TCP → FastAPI/session/SQLite with seeded synthetic PNGs. No OCR execution claim. */
class NativeSourceProofTest {
    private val base = InstrumentationRegistry.getArguments().getString("sourceProofBaseUrl") ?: "http://10.0.2.2:18185"
    private val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    private fun login(client: SessionClient, name: String) = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())
    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun ownServerImageMatchesDigestFrameAndPixelsThroughTheAsyncGateway(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha")
            val product = ProductHttp(endpoint, client).document(client.lease(), "a".repeat(32), CallCancellation())
            val evidence = SourceEvidence.fromProduct(product)
            assertEquals(SourceFrame(120, 80), evidence.target.frame)
            assertTrue(evidence.spans.isEmpty()); assertEquals(5, evidence.fields.size)
            val bytes = SourceHttp(endpoint, client, client.lease()).image(evidence.target, CallCancellation())
            try { assertEquals(product.sha256, digest(bytes)) } finally { bytes.fill(0) }
            val image = androidSourceGateway(endpoint, client).load(evidence) as BitmapSourceImage
            try {
                assertEquals(120, image.width); assertEquals(80, image.height)
                assertEquals(Color.RED, image.bitmap.getPixel(0, 0))
            } finally { image.close() }
            assertThrows(IllegalStateException::class.java) { image.bitmap }
        } finally { client.logout(CallCancellation()) }
    }

    @Test fun switchedOwnerCannotUseOldLeaseOrReadThePreviousOwnersSource(): Unit = runBlocking {
        val client = client()
        try {
            login(client, "alpha")
            val alpha = SourceEvidence.fromProduct(ProductHttp(endpoint, client).document(client.lease(), "a".repeat(32), CallCancellation()))
            val staleHttp = SourceHttp(endpoint, client, client.lease())
            login(client, "beta")
            assertThrows(SessionClient.StaleSessionException::class.java) { staleHttp.image(alpha.target, CallCancellation()) }
            val denied = assertThrows(SourceHttpException::class.java) {
                SourceHttp(endpoint, client, client.lease()).image(alpha.target, CallCancellation())
            }
            assertEquals(404, denied.status)
            val beta = SourceEvidence.fromProduct(ProductHttp(endpoint, client).document(client.lease(), "b".repeat(32), CallCancellation()))
            val image = androidSourceGateway(endpoint, client).load(beta) as BitmapSourceImage
            try { assertEquals(Color.BLUE, image.bitmap.getPixel(0, 0)) } finally { image.close() }
        } finally { client.logout(CallCancellation()) }
    }
}
