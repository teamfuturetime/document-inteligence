package vn.edu.docintel.android.upload

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.util.Collections
import vn.edu.docintel.android.session.JsonContract

sealed interface DocumentValue {
    data object Missing : DocumentValue
    data class Text(val text: String) : DocumentValue
    data class Integer(val number: Long) : DocumentValue
}

data class MachineField(val fieldId: String, val value: DocumentValue, val observation: String)

data class ProductDocument(
    val documentId: String,
    val runId: String,
    val documentType: String,
    val dataOrigin: String,
    val sha256: String,
    val status: String,
    val machineFields: List<MachineField>,
    val review: Map<String, Any?>?,
    val payload: Map<String, Any?>,
    val invoice: vn.edu.docintel.android.invoice.InvoiceSnapshot? = null,
) {
    val terminal get() = status in setOf("succeeded", "failed", "unavailable")
    override fun toString() = "ProductDocument[status=$status, content redacted]"
}

/** Backend DocumentDetail mapping. Prediction and persisted review remain separate. */
object ProductJson {
    const val MAX_RESPONSE_BYTES = 2_097_152
    private val hexId = Regex("[0-9a-f]{32}")
    private val digest = Regex("[0-9a-f]{64}")
    private val kinds = setOf("hoa_don", "don_de_nghi")
    private val states = setOf("queued", "running", "succeeded", "failed", "unavailable")

    fun decode(bytes: ByteArray): ProductDocument {
        val root = objectResponse(bytes)
        val id = root.text("document_id").also { requireContract(hexId.matches(it)) }
        val kind = root.text("document_type").also { requireContract(it in kinds) }
        val origin = root.text("data_origin").also { requireContract(it in setOf("synthetic", "sample")) }
        val sha = root.text("input_sha256").also { requireContract(digest.matches(it)) }
        val run = objectValue(root["run"])
        val runId = run.text("run_id").also { requireContract(hexId.matches(it)) }
        requireContract(root["is_latest_run"] == true && root.text("latest_run_id") == runId)
        val status = run.text("status").also { requireContract(it in states) }
        requireContract(root.text("status") == status)
        vn.edu.docintel.android.recognition.RunRecognition.fromWire(run, status)
        val seen = mutableSetOf<String>()
        val definitions = arrayValue(root["definitions"]).map { objectValue(it).text("field_id") }.toSet()
        val fields = arrayValue(run["fields"]).map {
            val field = objectValue(it)
            val key = field.text("field_id")
            requireContract(key in definitions && seen.add(key))
            val observation = field.text("observation").also { text -> requireContract(text in setOf("found", "not_found", "unknown")) }
            requireContract(field.containsKey("normalized_value"))
            MachineField(key, documentValue(field["normalized_value"]), observation)
        }
        val review = if (root["review"] == null) null else objectValue(root["review"])
        return ProductDocument(id, runId, kind, origin, sha, status, fields, review, root,
            vn.edu.docintel.android.invoice.InvoiceMapping.fromWire(kind, status, run, review))
    }

    /** Shared strict product JSON reader: keeps byte/depth/node budgets and duplicate-key rejection. */
    internal fun objectResponse(bytes: ByteArray): Map<String, Any?> = JsonContract.read(bytes, MAX_RESPONSE_BYTES) {
        objectValue(value(0, intArrayOf(100_000)))
    }

    fun documentValue(value: Any?): DocumentValue = when (value) {
        null -> DocumentValue.Missing
        is String -> DocumentValue.Text(value)
        is Long -> DocumentValue.Integer(value)
        else -> throw IOException("Invalid product field value")
    }

    private fun JsonReader.value(depth: Int, budget: IntArray): Any? {
        requireContract(depth <= 48 && --budget[0] >= 0)
        return when (peek()) {
            JsonToken.NULL -> { nextNull(); null }
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.STRING -> nextString()
            JsonToken.NUMBER -> {
                val number = nextString()
                number.toLongOrNull() ?: number.toDoubleOrNull()?.takeIf { it.isFinite() }
                    ?: throw IOException("Invalid product JSON number")
            }
            JsonToken.BEGIN_ARRAY -> {
                beginArray(); val values = mutableListOf<Any?>()
                while (hasNext()) values.add(value(depth + 1, budget))
                endArray(); Collections.unmodifiableList(values)
            }
            JsonToken.BEGIN_OBJECT -> {
                beginObject(); val fields = linkedMapOf<String, Any?>()
                while (hasNext()) {
                    val key = nextName()
                    requireContract(!fields.containsKey(key))
                    fields[key] = value(depth + 1, budget)
                }
                endObject(); Collections.unmodifiableMap(fields)
            }
            else -> throw IOException("Invalid product JSON value")
        }
    }
}

internal fun requireContract(valid: Boolean) { if (!valid) throw IOException("Invalid backend product contract") }
@Suppress("UNCHECKED_CAST")
internal fun objectValue(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: throw IOException("Expected product object")
internal fun arrayValue(value: Any?): List<*> = value as? List<*> ?: throw IOException("Expected product array")
internal fun Map<String, Any?>.text(name: String): String = this[name] as? String ?: throw IOException("Expected product string")
