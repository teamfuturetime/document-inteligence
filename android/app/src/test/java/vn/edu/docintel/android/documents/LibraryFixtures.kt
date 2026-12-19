package vn.edu.docintel.android.documents

internal fun summaryWire(index: Int = 1): Map<String, Any?> = mapOf(
    "document_id" to index.toString(16).padStart(32, '0'), "latest_run_id" to (index + 100).toString(16).padStart(32, '0'),
    "filename" to "hóa_đơn_$index.png", "document_type" to "hoa_don", "status" to "succeeded", "review_status" to "confirmed",
    "input_sha256" to "c".repeat(64), "image_width" to 1200L, "image_height" to 1550L,
    "data_origin" to "synthetic", "created_at" to "2026-12-18T00:00:00+00:00",
)
