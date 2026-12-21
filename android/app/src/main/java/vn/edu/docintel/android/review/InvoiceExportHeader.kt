package vn.edu.docintel.android.review

import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import vn.edu.docintel.android.invoice.InvoiceMapping
import vn.edu.docintel.android.upload.DocumentValue

internal object InvoiceExportHeader {
    val flatKeys = setOf("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
    private val money = setOf("subtotal", "discount_amount", "tax_amount", "service_fee", "cash_received", "change_amount")

    fun verifyAdditional(data: Map<String, Any?>, expected: ReviewSnapshot) {
        val saved = expected.invoice ?: run { checkWire(false); return }
        checkWire(saved.header.keys == InvoiceMapping.HEADER && data.keys.containsAll(InvoiceMapping.HEADER))
        for (key in InvoiceMapping.HEADER) {
            val kind = when (key) {
                in money -> ExportScalar.Kind.MONEY
                "tax_rate" -> ExportScalar.Kind.DECIMAL
                "tax_included" -> ExportScalar.Kind.TAX_INCLUDED
                "invoice_time" -> ExportScalar.Kind.TIME
                else -> ExportScalar.Kind.TEXT
            }
            ExportScalar.verify(data[key], checkNotNull(saved.header[key]), kind)
        }
    }

    fun verifyFlat(data: Map<String, Any?>, expected: ReviewSnapshot) {
        checkWire(expected.effective.keys == flatKeys && data.keys.containsAll(flatKeys))
        for (key in flatKeys) {
            val value = checkNotNull(expected.effective[key])
            ExportScalar.verify(data[key], value, if (key == "total_amount") ExportScalar.Kind.MONEY else ExportScalar.Kind.TEXT, nullable = false)
            if (key != "total_amount") checkWire((data[key] as String).isNotBlank())
        }
        checkWire(data["currency"] == "VND")
        checkWire(validDate(data["invoice_date"] as String))
    }

    private fun validDate(text: String): Boolean {
        if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(text)) return false
        val year = text.substring(0, 4).toInt()
        if (year == 0) return false
        return try {
            GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT).apply {
                gregorianChange = Date(Long.MIN_VALUE)
                isLenient = false
                clear()
                set(year, text.substring(5, 7).toInt() - 1, text.substring(8, 10).toInt())
            }.timeInMillis
            true
        } catch (_: IllegalArgumentException) { false }
    }
}
