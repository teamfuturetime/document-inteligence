package vn.edu.docintel.android.review

/** Validate an export receipt, never construct one from UI edits. Server bytes stay untouched. */
object ReviewExports {
    fun verify(root: Map<String, Any?>, expected: ReviewSnapshot) {
        ExportEnvelope.verify(root, expected)
        val data = wireObject(root["data"]).mapValues { wireValue(it.value) }
        checkWire(data == expected.effective && data.values.none { it == vn.edu.docintel.android.upload.DocumentValue.Missing })
        ExportProvenance.verify(root["provenance"], expected)
        vn.edu.docintel.android.history.HistoryTime.parse(root["exported_at"])
    }
}
