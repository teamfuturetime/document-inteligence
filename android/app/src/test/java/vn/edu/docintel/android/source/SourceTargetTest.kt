package vn.edu.docintel.android.source

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceTargetTest {
    @Test fun identityUsesDocumentRunDigestAndServerFrame() {
        val p = sourceProduct()
        val target = SourceTarget.fromProduct(p)
        assertEquals(p.documentId, target.review.documentId)
        assertEquals(p.runId, target.review.runId)
        assertEquals(p.sha256, target.review.inputSha256)
        assertEquals(SourceFrame(1200, 1550), target.frame)
        assertFalse(target.toString().contains(p.documentId))
    }
    @Test fun refusesMismatchedIdentityAndMalformedDimensions() {
        val p = sourceProduct()
        val invalid = listOf(
            p.copy(documentId = "d".repeat(32)), p.copy(runId = "e".repeat(32)),
            p.copy(sha256 = "f".repeat(64)), p.copy(documentType = "unknown"),
            p.copy(payload = p.payload + ("image_width" to 1.5)),
            p.copy(payload = p.payload + ("image_width" to Long.MAX_VALUE)),
            p.copy(payload = p.payload - "image_height"),
        )
        for (document in invalid) assertThrows(IOException::class.java) { SourceTarget.fromProduct(document) }
    }
}
