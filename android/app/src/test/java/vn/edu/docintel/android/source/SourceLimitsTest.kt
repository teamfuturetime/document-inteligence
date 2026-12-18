package vn.edu.docintel.android.source

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceLimitsTest {
    @Test fun normalizedResponseBudgetIsNotTheUploadBudget() {
        SourceLimits.requireLength(6L * 1024 * 1024)
        SourceLimits.requireLength(SourceLimits.MAX_BYTES.toLong())
        for (n in listOf(-1L, 0L, SourceLimits.MAX_BYTES + 1L, Long.MAX_VALUE)) {
            assertThrows(IOException::class.java) { SourceLimits.requireLength(n) }
        }
    }
    @Test fun frameValidationDoesNotOverflowAndPreservesPixelLimit() {
        SourceLimits.requireFrame(4000, 4000)
        for ((w, h) in listOf(0 to 1, -1 to 2, 4001 to 4000, Int.MAX_VALUE to Int.MAX_VALUE)) {
            assertThrows(IOException::class.java) { SourceLimits.requireFrame(w, h) }
        }
    }
    @Test fun samplingBoundsBothPortraitAndPanoramaWithoutUpscaling() {
        assertEquals(1, SourceLimits.sampleSize(1200, 1550))
        assertEquals(2, SourceLimits.sampleSize(2049, 1))
        assertEquals(4, SourceLimits.sampleSize(1, 8192))
        assertEquals(8192, SourceLimits.sampleSize(16_000_000, 1))
    }
    @Test fun smallDeviceHeapsReduceTheDownloadBudgetBeforeBufferAllocation() {
        assertEquals(8 * 1024 * 1024, SourceLimits.downloadBudget(128L * 1024 * 1024))
        assertEquals(16 * 1024 * 1024, SourceLimits.downloadBudget(256L * 1024 * 1024))
        assertEquals(SourceLimits.MAX_BYTES, SourceLimits.downloadBudget(Long.MAX_VALUE))
        assertThrows(IllegalArgumentException::class.java) { SourceLimits.downloadBudget(0) }
    }
}
