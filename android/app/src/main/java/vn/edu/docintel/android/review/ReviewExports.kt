package vn.edu.docintel.android.review

/** Validate an export receipt, never construct one from UI edits. Server bytes stay untouched. */
object ReviewExports {
    fun verify(root: Map<String, Any?>, expected: ReviewSnapshot) {
        checkWire(expected.confirmed && expected.valid)
        checkWire(root.keys == setOf("document_type", "schema_version", "document_id", "run_id", "revision", "data", "review_status", "provenance", "exported_at"))
        checkWire(root["document_type"] == expected.target.documentType && root["schema_version"] == "1.0.0")
        checkWire(root["document_id"] == expected.target.documentId && root["run_id"] == expected.target.runId)
        checkWire(wireLong(root["revision"]) == expected.revision && root["review_status"] == "confirmed")
        val data = wireObject(root["data"]).mapValues { wireValue(it.value) }
        checkWire(data == expected.effective && data.values.none { it == vn.edu.docintel.android.upload.DocumentValue.Missing })
        val provenance = wireObject(root["provenance"])
        checkWire(provenance["data_origin"] == expected.dataOrigin && provenance["prediction_source"] in setOf("model", "fixture"))
        checkWire(wireText(root["exported_at"]).isNotBlank())
    }
}
