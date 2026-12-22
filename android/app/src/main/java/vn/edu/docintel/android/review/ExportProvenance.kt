package vn.edu.docintel.android.review

internal object ExportProvenance {
    fun verify(raw: Any?, expected: ReviewSnapshot) {
        val value = wireObject(raw)
        checkWire(value.keys == setOf("data_origin", "prediction_source"))
        checkWire(expected.dataOrigin in setOf("synthetic", "sample"))
        checkWire(value["data_origin"] == expected.dataOrigin)
        checkWire(value["prediction_source"] in setOf("model", "fixture"))
    }
}
