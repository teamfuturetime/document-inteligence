package vn.edu.docintel.android.source

import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductJson

/** Controlled wire payload; exercises Android JsonReader rather than a preconstructed Kotlin map. */
class SourceEvidenceWireTest {
    private fun document(): String = """{
      "document_id":"${"a".repeat(32)}","latest_run_id":"${"b".repeat(32)}",
      "document_type":"hoa_don","data_origin":"synthetic","input_sha256":"${"c".repeat(64)}",
      "filename":"synthetic.png","image_width":1200,"image_height":1550,
      "image_url":"https://untrusted.invalid/not-followed","created_at":"2026-12-18T00:00:00Z",
      "status":"succeeded","is_latest_run":true,
      "definitions":[{"field_id":"seller_name","label":"Đơn vị bán hàng","value_type":"text","required":true}],
      "run":{"run_id":"${"b".repeat(32)}","status":"succeeded","created_at":"2026-12-18T00:00:00Z",
        "fields":[{"field_id":"seller_name","raw_value":null,"normalized_value":null,"observation":"not_found",
          "evidence_span_ids":["s1"],"confidence":{"method":"unknown","score":null}}],
        "spans":[{"span_id":"s1","page_index":0,"text":"CONTROLLED_PRIVATE_CANARY","box":[10.5,20,100.25,40],"ocr_score":null}]},
      "review":null} """

    @Test fun androidWireNumbersMapToFractionalSourceCoordinatesWithoutOcrTextOrUrls() {
        val evidence = SourceEvidence.fromProduct(ProductJson.decode(document().toByteArray()))
        assertEquals(SourceFrame(1200, 1550), evidence.target.frame)
        assertEquals(10.5, evidence.spans.getValue("s1").box.left, 0.0)
        assertEquals(100.25, evidence.spans.getValue("s1").box.right, 0.0)
        assertEquals(listOf("s1"), evidence.fields.getValue("seller_name").spanIds)
        assertFalse(evidence.toString().contains("PRIVATE_CANARY"))
        assertFalse(evidence.toString().contains("untrusted.invalid"))
    }
    @Test fun invalidDimensionAndDanglingEvidenceCannotBecomeViewerCoordinates() {
        val cases = listOf(
            JSONObject(document()).put("image_width", 1.5),
            JSONObject(document()).apply { getJSONObject("run").getJSONArray("spans").getJSONObject(0).put("page_index", 1) },
            JSONObject(document()).apply { getJSONObject("run").getJSONArray("fields").getJSONObject(0).put("evidence_span_ids", org.json.JSONArray("[\"absent\"]")) },
        )
        for (raw in cases) assertThrows(IOException::class.java) { SourceEvidence.fromProduct(ProductJson.decode(raw.toString().toByteArray())) }
    }
}
