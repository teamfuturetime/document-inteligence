package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ExportSchemaTest {
    @Test fun v1InvoicesAndApplicationsKeepTheirOriginalSchema() {
        val invoice = reviewFixture(status = "confirmed")
        assertEquals("1.0.0", ExportSchema.forSnapshot(invoice).wire)
        assertEquals(ExportSchema.V1, ExportSchema.forSnapshot(invoice.copy(target = invoice.target.copy(documentType = "don_de_nghi"))))
    }
    @Test fun actualInvoiceTableSelectsV2IndependentlyOfProviderMetadata() {
        val invoice = invoiceRevisionFixture(status = "confirmed")
        assertEquals("2.0.0", ExportSchema.forSnapshot(invoice).wire)
        assertEquals(ExportSchema.INVOICE_V2, ExportSchema.forSnapshot(invoice.copy(sourceDocument = null)))
    }
    @Test fun historicalRunsAndIncompleteOrWrongDocumentSchemasFailClosed() {
        val invoice = invoiceRevisionFixture(status = "confirmed")
        for (bad in listOf(invoice.copy(historical = true), invoice.copy(definitions = invoice.definitions.dropLast(1)),
            invoice.copy(definitions = invoice.definitions + invoice.definitions.first()),
            invoice.copy(target = invoice.target.copy(documentType = "don_de_nghi")), reviewFixture().copy(historical = true))) {
            assertThrows(IOException::class.java) { ExportSchema.forSnapshot(bad) }
        }
    }
}
