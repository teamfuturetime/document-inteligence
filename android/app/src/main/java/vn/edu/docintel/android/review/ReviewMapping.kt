package vn.edu.docintel.android.review

import vn.edu.docintel.android.text.withinCodePointLimit

import java.io.IOException
import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.upload.ProductDocument

/** Pure mapping of the actual DocumentDetail payload; never infers a missing deletion. */
object ReviewMapping {
    private val schemas = mapOf(
        "hoa_don" to setOf("invoice_number", "invoice_date", "seller_name", "total_amount", "currency"),
        "don_de_nghi" to setOf("full_name", "student_id", "date_of_birth", "class_name", "faculty", "request_content", "request_date"),
    )
    fun fromProduct(document: ProductDocument): ReviewSnapshot {
        checkWire(document.status == "succeeded")
        val allowed = schemas[document.documentType] ?: throw IOException("Unsupported review schema")
        val definitions = wireArray(document.payload["definitions"]).map {
            val field = wireObject(it)
            val type = wireText(field["value_type"]).also { value -> checkWire(value in setOf("text", "date", "integer", "currency")) }
            ReviewDefinition(wireText(field["field_id"]), wireText(field["label"]), type, field["required"] as? Boolean ?: throw IOException("Missing field requirement"))
        }
        checkWire(definitions.map { it.id }.toSet() == allowed && definitions.size == allowed.size)
        val review = document.review ?: throw IOException("Persisted review is not available")
        val revision = wireLong(review["revision"]).also { checkWire(it >= 1) }
        val status = wireText(review["review_status"]).also { checkWire(it in setOf("draft", "confirmed")) }
        wireText(review["saved_at"])
        val decisions = wireObject(review["fields"]).mapValues { (key, raw) ->
            checkWire(key in allowed)
            val field = wireObject(raw)
            checkWire(field.keys == setOf("is_reviewed", "reviewed_value"))
            val checked = field["is_reviewed"] as? Boolean ?: throw IOException("Invalid review decision")
            val value = wireValue(field["reviewed_value"])
            checkWire(checked || value == DocumentValue.Missing)
            ReviewDecision(checked, value)
        }
        val effective = wireObject(review["effective_data"]).also { checkWire(it.keys == allowed) }.mapValues { wireValue(it.value) }
        val validation = wireArray(review["validation_issues"]).map {
            val issue = wireObject(it)
            ReviewValidation(wireText(issue["field_path"]).also { key -> checkWire(key in allowed) }, wireText(issue["code"]), wireText(issue["message"]))
        }
        val machine = document.machineFields.associate { it.fieldId to it.value }
        checkWire(machine.keys == allowed && document.machineFields.size == allowed.size)
        val confidence = wireArray(wireObject(document.payload["run"])["fields"]).associate {
            val field = wireObject(it); val key = wireText(field["field_id"])
            checkWire(key in allowed)
            val raw = wireObject(field["confidence"])
            val method = (raw["method"] as? String ?: "unknown").also { m -> checkWire(m in setOf("unknown", "simulated", "heuristic", "calibrated")) }
            val score = raw["score"]?.let { number ->
                (number as? Number)?.toDouble()?.also { s -> checkWire(s.isFinite() && s in 0.0..1.0) }
                    ?: throw IOException("Invalid confidence score")
            }
            key to ReviewConfidence(score, method)
        }
        checkWire(confidence.keys == allowed)
        return ReviewSnapshot(ReviewTarget(document.documentId, document.runId, document.sha256, document.documentType),
            revision, status, definitions, machine, decisions, effective, validation, confidence, document.dataOrigin,
            vn.edu.docintel.android.invoice.InvoiceMapping.fromWire(document.documentType, document.status,
                wireObject(document.payload["run"]), review), document.payload["is_latest_run"] == false, document)
    }
}

internal fun checkWire(value: Boolean) { if (!value) throw IOException("Invalid persisted review contract") }
@Suppress("UNCHECKED_CAST")
internal fun wireObject(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: throw IOException("Expected review object")
internal fun wireArray(value: Any?): List<*> = value as? List<*> ?: throw IOException("Expected review array")
internal fun wireText(value: Any?): String = value as? String ?: throw IOException("Expected review text")
internal fun wireLong(value: Any?): Long = value as? Long ?: throw IOException("Expected review integer")
internal fun wireValue(value: Any?): DocumentValue = when (value) {
    null -> DocumentValue.Missing
    is Long -> DocumentValue.Integer(value)
    is String -> DocumentValue.Text(value).also { checkWire(value.withinCodePointLimit(16_000)) }
    else -> throw IOException("Invalid persisted field value")
}
