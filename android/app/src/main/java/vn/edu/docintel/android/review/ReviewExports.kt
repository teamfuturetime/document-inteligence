package vn.edu.docintel.android.review

/** Validate an export receipt, never construct one from UI edits. Server bytes stay untouched. */
object ReviewExports {
    fun verify(root: Map<String, Any?>, expected: ReviewSnapshot) {
        ExportEnvelope.verify(root, expected)
        val data = wireObject(root["data"]).mapValues { wireValue(it.value) }
        checkWire(data == expected.effective && data.values.none { it == vn.edu.docintel.android.upload.DocumentValue.Missing })
        val provenance = wireObject(root["provenance"])
        checkWire(provenance["data_origin"] == expected.dataOrigin && provenance["prediction_source"] in setOf("model", "fixture"))
        checkWire(wireText(root["exported_at"]).isNotBlank())
    }
}
