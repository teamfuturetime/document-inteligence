package vn.edu.docintel.android.documents

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

internal fun libraryWireRow(index: Int = 1): JSONObject = JSONObject()
    .put("document_id", index.toString(16).padStart(32, '0'))
    .put("latest_run_id", (index + 100).toString(16).padStart(32, '0'))
    .put("filename", "hóa_đơn_$index.png").put("document_type", "hoa_don")
    .put("status", "succeeded").put("review_status", "confirmed").put("input_sha256", "c".repeat(64))
    .put("image_width", 1200).put("image_height", 1550).put("data_origin", "synthetic")
    .put("created_at", "2026-12-18T00:00:00+00:00")

class LibraryJsonTest {
    private fun page() = JSONObject().put("items", JSONArray().put(libraryWireRow())).put("limit", 10).put("offset", 0).put("total", 11)
    @Test fun realAndroidWireMappingPreservesUnicodeAndPaginationMetadata() {
        val parsed = LibraryJson.page(page().toString().toByteArray(), PageRequest())
        assertEquals("hóa_đơn_1.png", parsed.items.single().filename)
        assertEquals(PageRequest(10, 10), parsed.next); assertEquals(11, parsed.total)
    }
    @Test fun wrongPageBadRowsAndUnboundedJsonNeverBecomeVisiblePages() {
        val cases = listOf(
            page().put("offset", 10), page().put("total", 0),
            page().put("items", JSONArray().put(libraryWireRow()).put(libraryWireRow())),
            page().put("items", JSONArray().put(libraryWireRow().put("review_status", "unknown"))),
            page().put("items", JSONArray().put(libraryWireRow().put("image_width", 1.5))),
        )
        for (raw in cases) assertThrows(IOException::class.java) { LibraryJson.page(raw.toString().toByteArray(), PageRequest()) }
        assertThrows(IOException::class.java) { LibraryJson.page(ByteArray(2_097_153), PageRequest()) }
    }
}
