package vn.edu.docintel.android.invoice

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceMappingTest {
    private val a = "a".repeat(32)
    private val b = "b".repeat(32)
    private val c = "c".repeat(32)
    private fun cell(value: Any? = "00004", observation: String = "found") = mapOf(
        "raw_value" to value?.toString(), "normalized_value" to value, "observation" to observation,
        "evidence_span_ids" to emptyList<String>(), "confidence" to mapOf("method" to "unknown", "score" to null))
    private fun row(id: String, cells: Map<String, Any?> = mapOf("product_code" to cell("001"), "quantity" to cell("1.5"), "discount_amount" to cell(0L))) = mapOf("row_id" to id, "cells" to cells)
    private fun run(rows: List<Any?> = listOf(row(a), row(b)), header: Map<String, Any?> = mapOf("seller_tax_id" to cell("00004"))) = mapOf<String, Any?>(
        "invoice" to mapOf("header" to header, "rows" to rows), "metadata" to mapOf("provider" to "gemini"), "warnings" to listOf("synthetic warning"))
    private fun edit(value: String?) = mapOf("is_reviewed" to true, "reviewed_value" to value)
    private fun review(rows: List<Any?> = listOf(mapOf("row_id" to a, "cells" to emptyMap<String, Any?>()), mapOf("row_id" to b, "cells" to emptyMap<String, Any?>())), header: Map<String, Any?> = emptyMap()) = mapOf<String, Any?>(
        "invoice_edits" to mapOf("header" to header, "rows" to rows), "invoice_errors" to emptyList<String>(), "invoice_warnings" to listOf("totals warning"))
    private fun decode(run: Map<String, Any?> = run(), review: Map<String, Any?>? = review()) = InvoiceMapping.fromWire("hoa_don", "succeeded", run, review)!!

    @Test fun decimalZeroLeadingDigitsAndDuplicateCodesRemainSeparate() {
        val value = decode()
        assertEquals(2, value.rows.size)
        assertEquals(listOf(a,b), value.rows.map { it.rowId })
        assertEquals(listOf(1,2), value.rows.map { it.lineNo })
        assertEquals(DocumentValue.Text("1.5"), value.rows[0].values["quantity"])
        assertEquals(DocumentValue.Text("001"), value.rows[1].values["product_code"])
        assertEquals(DocumentValue.Integer(0), value.rows[0].values["discount_amount"])
        assertEquals(DocumentValue.Text("00004"), value.header["seller_tax_id"])
        assertEquals(listOf("totals warning"), value.warnings)
        assertEquals(listOf("synthetic warning"), value.runWarnings)
    }

    @Test fun editOrderIsAuthoritativeAndNewRowsDeletionNullAndZeroDoNotFallback() {
        val edits = review(listOf(mapOf("row_id" to b, "cells" to mapOf("product_code" to edit(null), "quantity" to edit("1,50"), "unit_price" to edit("0 VND"))),
            mapOf("row_id" to c, "cells" to mapOf("product_name" to edit(" New   row "), "line_amount" to edit("10.000")))), mapOf("seller_tax_id" to edit(null)))
        val value = decode(review = edits)
        assertEquals(listOf(b,c), value.rows.map { it.rowId })
        assertEquals(DocumentValue.Missing, value.rows[0].values["product_code"])
        assertEquals(DocumentValue.Text("1.50"), value.rows[0].values["quantity"])
        assertEquals(DocumentValue.Integer(0), value.rows[0].values["unit_price"])
        assertEquals(DocumentValue.Text("New row"), value.rows[1].values["product_name"])
        assertEquals(DocumentValue.Integer(10000), value.rows[1].values["line_amount"])
        assertEquals(DocumentValue.Missing, value.header["seller_tax_id"])
        assertEquals(DocumentValue.Text("001"), value.machine.rows.first().cells["product_code"]!!.normalizedValue)
    }

    @Test fun absentCellsAndUnknownAreKeptWithoutInventedConfidenceOrEvidence() {
        val value = decode(run(listOf(row(a, mapOf("product_code" to cell(null,"unknown"))))), review(listOf(mapOf("row_id" to a,"cells" to emptyMap<String,Any?>()))))
        val cell = value.machine.rows.single().cells.getValue("product_code")
        assertEquals("unknown", cell.observation); assertNull(cell.confidence.score)
        assertTrue(cell.evidenceSpanIds.isEmpty()); assertEquals(DocumentValue.Missing, value.rows.single().values["quantity"])
    }

    @Test fun rejectsMissingInvoiceForSuccessfulGoogleOrOrphanedEditsButAllowsPendingAndBothV1Kinds() {
        assertThrows(IOException::class.java) { decode(mapOf("metadata" to mapOf("provider" to "gemini"))) }
        assertThrows(IOException::class.java) { decode(emptyMap()) }
        assertNull(InvoiceMapping.fromWire("hoa_don","queued",mapOf("metadata" to mapOf("provider" to "gemini")),null))
        for (kind in listOf("hoa_don","don_de_nghi")) assertNull(InvoiceMapping.fromWire(kind,"succeeded",emptyMap(),mapOf("invoice_edits" to null)))
        assertThrows(IOException::class.java) { InvoiceMapping.fromWire("don_de_nghi","succeeded",run(),review()) }
    }

    @Test fun rejectsDuplicateIdsUnknownColumnsMissingPropertiesAndRowOverflow() {
        for (bad in listOf(run(listOf(row(a),row(a))), run(List(201) { row(a) }), run(listOf(mapOf("cells" to emptyMap<String,Any?>()))),
            run(listOf(row(a,mapOf("invented" to cell())))), mapOf("invoice" to mapOf("rows" to emptyList<Any>())))) {
            assertThrows(IOException::class.java) { decode(bad) }
        }
        assertThrows(IOException::class.java) { decode(review=review(listOf(mapOf("row_id" to a,"cells" to emptyMap<String,Any?>()),mapOf("row_id" to a,"cells" to emptyMap<String,Any?>())))) }
        assertThrows(IOException::class.java) { decode(review=mapOf("invoice_edits" to mapOf("header" to emptyMap<String,Any?>()))) }
    }

    @Test fun invalidEditsScoresEvidenceAndNumericTypesCannotMasqueradeAsNull() {
        assertThrows(IOException::class.java) { decode(review=review(header=mapOf("tax_rate" to mapOf("is_reviewed" to true)))) }
        assertThrows(IOException::class.java) { decode(review=review(header=mapOf("tax_rate" to mapOf("is_reviewed" to false,"reviewed_value" to null)))) }
        for (bad in listOf(cell(1.5), cell(true), cell() + ("confidence" to mapOf("method" to "unknown", "score" to 0.5)),
            cell() + ("evidence_span_ids" to listOf("missing")), cell() - "normalized_value", cell() + ("raw_value" to "x".repeat(2049)))) {
            assertThrows(IOException::class.java) { decode(run(header=mapOf("tax_rate" to bad))) }
        }
    }

    @Test fun unicodeWhitespaceMoneyAndTaxNormalizationMatchBackendWithoutLosingInvalidText() {
        val value = decode(review=review(header=mapOf("buyer_name" to edit("\u0085\u001c"), "tax_rate" to edit(" 7,5 % "),
            "subtotal" to edit("١٢٣ VND"), "cash_received" to edit("1.234.567 đồng"), "service_fee" to edit("1.23"))))
        assertEquals(DocumentValue.Missing,value.header["buyer_name"])
        assertEquals(DocumentValue.Text("7.5"),value.header["tax_rate"])
        assertEquals(DocumentValue.Integer(123),value.header["subtotal"])
        assertEquals(DocumentValue.Integer(1234567),value.header["cash_received"])
        assertEquals(DocumentValue.Text("1.23"),value.header["service_fee"])
    }

    @Test fun fullConfidenceAndExistingEvidenceAreRetained() {
        val raw = cell("x") + mapOf("evidence_span_ids" to listOf("s1"), "confidence" to mapOf("method" to "heuristic", "score" to 0.4,
            "ocr_score" to 0.2,"policy_version" to "synthetic-v1", "mapping_signals" to mapOf("source" to "test"), "reason_codes" to listOf("SYNTHETIC")))
        val value = decode(run(header=mapOf("buyer_name" to raw)) + ("spans" to listOf(mapOf("span_id" to "s1"))))
        val c = value.machine.header.getValue("buyer_name")
        assertEquals(listOf("s1"), c.evidenceSpanIds); assertEquals(0.4,c.confidence.score!!,0.0)
        assertEquals("synthetic-v1",c.confidence.policyVersion)
        assertFalse(value.toString().contains("buyer_name")); assertFalse(c.toString().contains("raw_value"))
    }

    @Test fun v2CannotUseFiveFieldSaveConfirmOrExportGateBeforeEditorIsIntegrated() {
        val snapshot = ReviewSnapshot(ReviewTarget(a,b,"c".repeat(64),"hoa_don"),1,"draft",emptyList(),emptyMap(),emptyMap(),emptyMap(),emptyList(),invoice=decode())
        val state = ReviewUiState(snapshot=snapshot, accessVerified=true, draft=mapOf("seller_name" to ReviewDecision(true,DocumentValue.Text("x"))))
        assertFalse(state.canEdit); assertFalse(state.canSave); assertFalse(state.canConfirm); assertFalse(state.canExport)
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.save(snapshot,state.draft) }
        assertThrows(IllegalArgumentException::class.java) { ReviewRequests.revision(snapshot) }
    }
}
