package vn.edu.docintel.android.source

import vn.edu.docintel.android.upload.ProductDocument

internal fun sourceProduct(): ProductDocument {
    val run = mapOf("run_id" to "b".repeat(32), "spans" to listOf(
        mapOf("span_id" to "s1", "page_index" to 0L, "box" to listOf(10.5, 20L, 100L, 40L)),
    ), "fields" to listOf(mapOf("field_id" to "seller_name", "evidence_span_ids" to listOf("s1"))))
    val root = mapOf("document_id" to "a".repeat(32), "input_sha256" to "c".repeat(64),
        "image_width" to 1200L, "image_height" to 1550L, "run" to run,
        "definitions" to listOf(mapOf("field_id" to "seller_name", "label" to "Đơn vị bán hàng")))
    return ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64),
        "succeeded", emptyList(), null, root)
}
