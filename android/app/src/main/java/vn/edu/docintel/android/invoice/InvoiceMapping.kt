package vn.edu.docintel.android.invoice

import java.io.IOException
import java.text.Normalizer
import java.util.Collections
import vn.edu.docintel.android.text.withinCodePointLimit
import vn.edu.docintel.android.upload.DocumentValue

/** Backend DocumentDetail invoice data, never an export artifact or editor draft. */
data class InvoiceConfidence(val method: String, val score: Double?, val ocrScore: Double?,
    val policyVersion: String?, val mappingSignals: Map<String, Any?>, val reasonCodes: List<String>) {
    override fun toString() = "InvoiceConfidence[content redacted]"
}
data class InvoiceCell(val rawValue: String?, val normalizedValue: DocumentValue, val observation: String,
    val evidenceSpanIds: List<String>, val confidence: InvoiceConfidence) {
    override fun toString() = "InvoiceCell[observation=$observation,content redacted]"
}
data class InvoiceMachineRow(val rowId: String, val cells: Map<String, InvoiceCell>) {
    override fun toString() = "InvoiceMachineRow[content redacted]"
}
data class InvoiceMachine(val header: Map<String, InvoiceCell>, val rows: List<InvoiceMachineRow>) {
    override fun toString() = "InvoiceMachine[content redacted]"
}
data class InvoiceEdit(val reviewedValue: String?) {
    override fun toString() = "InvoiceEdit[content redacted]"
}
data class InvoiceEditedRow(val rowId: String, val cells: Map<String, InvoiceEdit>) {
    override fun toString() = "InvoiceEditedRow[content redacted]"
}
data class InvoiceEdits(val header: Map<String, InvoiceEdit>, val rows: List<InvoiceEditedRow>) {
    override fun toString() = "InvoiceEdits[content redacted]"
}
data class InvoiceRow(val rowId: String, val lineNo: Int, val values: Map<String, DocumentValue>) {
    override fun toString() = "InvoiceRow[lineNo=$lineNo,content redacted]"
}
data class InvoiceSnapshot(val machine: InvoiceMachine, val edits: InvoiceEdits?,
    val header: Map<String, DocumentValue>, val rows: List<InvoiceRow>,
    val errors: List<String>, val warnings: List<String>, val runWarnings: List<String>,
    val validationKnown: Boolean = true) {
    override fun toString() = "InvoiceSnapshot[content redacted]"
}

/** Pure decoder/merge matching domain.invoice.InvoiceEdits.resolve; malformed v2 fails closed. */
object InvoiceMapping {
    val HEADER = setOf("invoice_time", "seller_address", "seller_tax_id", "seller_phone", "buyer_name", "buyer_address",
        "buyer_tax_id", "subtotal", "discount_amount", "tax_rate", "tax_amount", "tax_included", "service_fee",
        "payment_method", "cash_received", "change_amount")
    val COLUMNS = setOf("product_code", "product_name", "unit", "quantity", "unit_price", "discount_amount", "line_amount")
    private val money = setOf("unit_price", "discount_amount", "line_amount", "subtotal", "tax_amount", "service_fee", "cash_received", "change_amount")
    private val rowId = Regex("[a-f0-9]{32}")

    fun fromWire(kind: String, status: String, run: Map<String, Any?>, review: Map<String, Any?>?): InvoiceSnapshot? {
        val raw = run["invoice"]
        val editRaw = review?.get("invoice_edits")
        val google = (run["metadata"] as? Map<*, *>)?.get("provider") == "gemini"
        if (raw == null) {
            contract(editRaw == null && !(google && status == "succeeded"))
            contract(review?.get("invoice_errors") == null || messages(review["invoice_errors"]).isEmpty())
            contract(review?.get("invoice_warnings") == null || messages(review["invoice_warnings"]).isEmpty())
            return null
        }
        contract(kind == "hoa_don")
        val machine = machine(raw, spans(run["spans"]))
        val edits = if (review != null) edits(editRaw) else null
        val header = resolve(HEADER, machine.header, edits?.header.orEmpty())
        val sources = machine.rows.associateBy { it.rowId }
        val rows = edits?.rows?.mapIndexed { i, row ->
            InvoiceRow(row.rowId, i + 1, resolve(COLUMNS, sources[row.rowId]?.cells.orEmpty(), row.cells))
        } ?: machine.rows.mapIndexed { i, row -> InvoiceRow(row.rowId, i + 1, resolve(COLUMNS, row.cells, emptyMap())) }
        return InvoiceSnapshot(machine, edits, header, frozen(rows), messages(review?.get("invoice_errors")),
            messages(review?.get("invoice_warnings")), messages(run["warnings"]),
            validationKnown = review?.get("invoice_errors") is List<*>)
    }

    private fun machine(raw: Any?, spanIds: Set<String>): InvoiceMachine {
        val value = obj(raw); contract(value.keys == setOf("header", "rows"))
        val rows = array(value["rows"]).also { contract(it.size <= 200) }.map { item ->
            val row = obj(item); contract(row.keys == setOf("row_id", "cells"))
            InvoiceMachineRow(id(row["row_id"]), cells(row["cells"], COLUMNS, spanIds))
        }
        contract(rows.map { it.rowId }.toSet().size == rows.size)
        return InvoiceMachine(cells(value["header"], HEADER, spanIds), frozen(rows))
    }

    private fun cells(raw: Any?, keys: Set<String>, spans: Set<String>): Map<String, InvoiceCell> = immutable(obj(raw).mapValues { (key, item) ->
        contract(key in keys)
        val cell = obj(item)
        contract(cell.keys.containsAll(setOf("raw_value", "normalized_value", "observation")))
        contract(cell.keys.all { it in setOf("raw_value", "normalized_value", "observation", "evidence_span_ids", "confidence") })
        contract(!cell.containsKey("confidence") || cell["confidence"] != null)
        val observation = text(cell["observation"]).also { contract(it in setOf("found", "unknown", "not_found")) }
        val evidence = if (cell.containsKey("evidence_span_ids")) strings(cell["evidence_span_ids"]) else emptyList()
        contract(evidence.all { it in spans })
        InvoiceCell(nullableText(cell["raw_value"], 2048), scalar(cell["normalized_value"]), observation, evidence, confidence(cell["confidence"]))
    })

    private fun edits(raw: Any?): InvoiceEdits {
        val value = obj(raw); contract(value.keys == setOf("header", "rows"))
        fun fields(raw: Any?, keys: Set<String>) = immutable(obj(raw).mapValues { (key, item) ->
            contract(key in keys)
            val edit = obj(item); contract(edit.keys == setOf("is_reviewed", "reviewed_value") && edit["is_reviewed"] == true)
            InvoiceEdit(nullableText(edit["reviewed_value"], 2048))
        })
        val rows = array(value["rows"]).also { contract(it.size <= 200) }.map {
            val row = obj(it); contract(row.keys == setOf("row_id", "cells"))
            InvoiceEditedRow(id(row["row_id"]), fields(row["cells"], COLUMNS))
        }
        contract(rows.map { it.rowId }.toSet().size == rows.size)
        return InvoiceEdits(fields(value["header"], HEADER), frozen(rows))
    }

    private fun resolve(keys: Set<String>, source: Map<String, InvoiceCell>, edits: Map<String, InvoiceEdit>) = immutable(keys.associateWith { key ->
        if (edits.containsKey(key)) normalized(key, edits.getValue(key).reviewedValue)
        else source[key]?.normalizedValue ?: DocumentValue.Missing
    })

    private fun normalized(key: String, raw: String?): DocumentValue {
        if (raw == null) return DocumentValue.Missing
        // Python text_value uses Unicode whitespace (including NEXT LINE and separators).
        val value = Normalizer.normalize(raw, Normalizer.Form.NFC).map {
            if (it.isWhitespace() || Character.isSpaceChar(it) || it == '\u0085' || it in '\u001c'..'\u001f') ' ' else it
        }.joinToString("").trim().splitToSequence(Regex(" +")).filter { it.isNotEmpty() }.joinToString(" ")
        if (value.isEmpty()) return DocumentValue.Missing
        if (key in money) {
            val number = value.replace(Regex("\\s*(VND|VNĐ|đ|đồng)\\s*$", RegexOption.IGNORE_CASE), "").trim().map {
                if (Character.isDigit(it)) ('0'.code + Character.digit(it, 10)).toChar() else it
            }.joinToString("")
            if (Regex("[0-9]+").matches(number) || Regex("[0-9]{1,3}([., ])[0-9]{3}(?:\\1[0-9]{3})*").matches(number)) {
                number.replace(Regex("[., ]"), "").toLongOrNull()?.takeIf { it <= 9_007_199_254_740_991L }?.let { return DocumentValue.Integer(it) }
            }
        }
        return DocumentValue.Text(if (key in setOf("quantity", "tax_rate")) {
            (if (key == "tax_rate") value.removeSuffix("%").trim() else value).replace(',', '.')
        } else value)
    }

    private fun confidence(raw: Any?): InvoiceConfidence {
        val value = if (raw == null) emptyMap() else obj(raw)
        fun score(key: String): Double? = value[key]?.let { n ->
            (n as? Number)?.toDouble()?.also { contract(it.isFinite() && it in 0.0..1.0) } ?: invalid()
        }
        val method = (value["method"] ?: "unknown").let(::text)
        contract(method in setOf("unknown", "simulated", "heuristic", "calibrated"))
        val score = score("score"); val ocr = score("ocr_score")
        contract(method != "unknown" || score == null && ocr == null)
        val signals = value["mapping_signals"]?.let(::obj).orEmpty()
        contract(signals.values.all { it is String || it is Boolean || it is Long || it is Double && it.isFinite() })
        return InvoiceConfidence(method, score, ocr, nullableText(value["policy_version"], 16_000), immutable(signals),
            value["reason_codes"]?.let(::strings) ?: emptyList())
    }

    private fun spans(raw: Any?): Set<String> = if (raw == null) emptySet() else array(raw).map { text(obj(it)["span_id"]) }.let {
        contract(it.toSet().size == it.size); it.toSet()
    }
    private fun scalar(raw: Any?): DocumentValue = when(raw) {
        null -> DocumentValue.Missing
        is String -> DocumentValue.Text(raw.also { contract(it.withinCodePointLimit(16_000)) })
        is Long -> DocumentValue.Integer(raw)
        else -> invalid()
    }
    private fun messages(raw: Any?): List<String> = if (raw == null) emptyList() else strings(raw)
    private fun strings(raw: Any?) = frozen(array(raw).map { text(it).also { s -> contract(s.withinCodePointLimit(16_000)) } })
    private fun id(raw: Any?) = text(raw).also { contract(rowId.matches(it)) }
    private fun nullableText(raw: Any?, limit: Int): String? = raw?.let { text(it).also { s -> contract(s.withinCodePointLimit(limit)) } }
    private fun text(raw: Any?) = raw as? String ?: invalid()
    private fun array(raw: Any?) = raw as? List<*> ?: invalid()
    @Suppress("UNCHECKED_CAST") private fun obj(raw: Any?): Map<String, Any?> {
        val value = raw as? Map<*, *> ?: invalid(); contract(value.keys.all { it is String })
        return value as Map<String, Any?>
    }
    private fun contract(valid: Boolean) { if (!valid) invalid() }
    private fun invalid(): Nothing = throw IOException("Invalid invoice DocumentDetail contract")
    private fun <K,V> immutable(value: Map<K,V>): Map<K,V> = Collections.unmodifiableMap(LinkedHashMap(value))
    private fun <T> frozen(value: List<T>): List<T> = Collections.unmodifiableList(ArrayList(value))
}
