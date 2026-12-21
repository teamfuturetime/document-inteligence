package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class ExportScalarTest {
    @Test fun optionalNullIsNotZeroEmptyOrMissingMember() {
        for (kind in ExportScalar.Kind.entries) ExportScalar.verify(null, DocumentValue.Missing, kind)
        for (expected in listOf(DocumentValue.Integer(0), DocumentValue.Text(""), DocumentValue.Text("null"))) {
            assertThrows(IOException::class.java) { ExportScalar.verify(null, expected, ExportScalar.Kind.TEXT) }
        }
        assertThrows(IOException::class.java) { ExportScalar.verify(null, DocumentValue.Missing, ExportScalar.Kind.TEXT, nullable = false) }
        ExportScalar.verify("", DocumentValue.Text(""), ExportScalar.Kind.TEXT)
        ExportScalar.verify(0L, DocumentValue.Integer(0), ExportScalar.Kind.MONEY)
    }
    @Test fun moneyRequiresBoundedIntegerAndExactPersistedValue() {
        for (amount in listOf(0L, 1L, 9_007_199_254_740_991L)) ExportScalar.verify(amount, DocumentValue.Integer(amount), ExportScalar.Kind.MONEY)
        for (bad in listOf(-1L, 9_007_199_254_740_992L, 1.0, "1", true)) {
            assertThrows(IOException::class.java) { ExportScalar.verify(bad, DocumentValue.Integer(1), ExportScalar.Kind.MONEY) }
        }
        assertThrows(IOException::class.java) { ExportScalar.verify(2L, DocumentValue.Integer(1), ExportScalar.Kind.MONEY) }
    }
    @Test fun decimalRetainsPrecisionAndNeverAcceptsNumericOrLocalizedSubstitutes() {
        for (text in listOf("1.5", "1.50", "0001.00", "0", "1234567890123456.12345678")) {
            ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.DECIMAL)
        }
        for (text in listOf("1,5", "1e2", "+1", "-1", ".5", "1.", "1.123456789", "12345678901234567", "١.٥")) {
            assertThrows(IOException::class.java) { ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.DECIMAL) }
        }
        assertThrows(IOException::class.java) { ExportScalar.verify("1.5", DocumentValue.Text("1.50"), ExportScalar.Kind.DECIMAL) }
        assertThrows(IOException::class.java) { ExportScalar.verify(1L, DocumentValue.Text("1"), ExportScalar.Kind.DECIMAL) }
    }
    @Test fun textPreservesLeadingZeroVietnameseAndSupplementaryCharactersExactly() {
        for (text in listOf("001", "Hóa đơn thử nghiệm", "Cửa hàng 🛒", "e\u0301")) {
            ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.TEXT)
        }
        for (text in listOf("\uD800", "\uDC00", "a\uD800b")) {
            assertThrows(IOException::class.java) { ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.TEXT) }
        }
        assertThrows(IOException::class.java) { ExportScalar.verify("é", DocumentValue.Text("e\u0301"), ExportScalar.Kind.TEXT) }
    }
    @Test fun taxAndTimeLiteralsFollowTheServerDomain() {
        for (text in listOf("yes", "no")) ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.TAX_INCLUDED)
        for (text in listOf("00:00", "23:59", "1٢:3٤")) ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.TIME)
        for (text in listOf("24:00", "12:60", "1:00", "12:00:00", "")) {
            assertThrows(IOException::class.java) { ExportScalar.verify(text, DocumentValue.Text(text), ExportScalar.Kind.TIME) }
        }
        for (bad in listOf("unknown", "YES", "", true, 0L)) {
            assertThrows(IOException::class.java) { ExportScalar.verify(bad, DocumentValue.Text(bad.toString()), ExportScalar.Kind.TAX_INCLUDED) }
        }
    }
}
