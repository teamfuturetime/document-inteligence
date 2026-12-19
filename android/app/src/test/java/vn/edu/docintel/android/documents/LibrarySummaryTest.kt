package vn.edu.docintel.android.documents

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LibrarySummaryTest {
    @Test fun preservesUnicodeMetadataWithoutTreatingAConfirmedRowAsReviewData() {
        val row = LibrarySummary.fromWire(summaryWire())
        assertEquals("hóa_đơn_1.png", row.filename); assertEquals("confirmed", row.reviewStatus)
        assertEquals(1200, row.imageWidth)
        assertFalse(row.toString().contains(row.filename)); assertFalse(row.toString().contains(row.documentId))
        assertNull(LibrarySummary.fromWire(summaryWire() + ("review_status" to null)).reviewStatus)
        val emojiName = "😀".repeat(190) + ".png"
        assertEquals(emojiName, LibrarySummary.fromWire(summaryWire() + ("filename" to emojiName)).filename)
    }
    @Test fun rejectsMalformedIdentitiesStatusesDimensionsAndMissingReviewFlag() {
        for (invalid in listOf(
            summaryWire() + ("document_id" to "../source"), summaryWire() + ("latest_run_id" to "f".repeat(31)),
            summaryWire() + ("input_sha256" to "unknown"), summaryWire() + ("status" to "confirmed"),
            summaryWire() + ("review_status" to "succeeded"), summaryWire() - "review_status",
            summaryWire() + ("image_width" to 1.5), summaryWire() + ("image_height" to 0L),
            summaryWire() + ("data_origin" to "real"), summaryWire() + ("filename" to ""),
        )) assertThrows(IOException::class.java) { LibrarySummary.fromWire(invalid) }
    }
}
