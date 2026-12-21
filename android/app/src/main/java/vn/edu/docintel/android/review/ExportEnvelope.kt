package vn.edu.docintel.android.review

/** Export identity is checked independently of the version-specific business data. */
internal object ExportEnvelope {
    private val keys = setOf("document_type", "schema_version", "document_id", "run_id", "revision", "data", "review_status", "provenance", "exported_at")

    fun verify(root: Map<String, Any?>, expected: ReviewSnapshot): ExportSchema {
        checkWire(expected.confirmed && expected.valid)
        val schema = ExportSchema.forSnapshot(expected)
        checkWire(root.keys == keys)
        checkWire(root["document_type"] == expected.target.documentType && root["schema_version"] == schema.wire)
        checkWire(root["document_id"] == expected.target.documentId && root["run_id"] == expected.target.runId)
        checkWire(wireLong(root["revision"]) == expected.revision && root["review_status"] == "confirmed")
        return schema
    }
}
