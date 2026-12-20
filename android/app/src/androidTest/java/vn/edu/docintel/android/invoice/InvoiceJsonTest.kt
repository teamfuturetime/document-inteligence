package vn.edu.docintel.android.invoice

import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductJson
import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.review.ReviewJson
import vn.edu.docintel.android.review.ReviewUiState

class InvoiceJsonTest {
    private fun fixture() = InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() }
    @Test fun androidReaderMapsCanonicalDocumentDetailAndKeepsV2ReadOnly() {
        val bytes=fixture()
        val document=ProductJson.decode(bytes)
        assertNotNull(document.invoice)
        assertEquals(2,document.invoice!!.rows.size)
        assertEquals(DocumentValue.Text("1.5"),document.invoice.rows[0].values["quantity"])
        assertEquals(DocumentValue.Integer(0),document.invoice.rows[1].values["discount_amount"])
        val review=ReviewJson.snapshot(bytes)
        assertNotNull(review.invoice);assertFalse(ReviewUiState(snapshot=review,accessVerified=true).canConfirm)
    }
    @Test fun truncatedDuplicateAndOversizedV2FailClosed() {
        val bytes=fixture()
        assertThrows(IOException::class.java) { ProductJson.decode(bytes.copyOf(bytes.size/2)) }
        assertThrows(IOException::class.java) { ProductJson.decode(ByteArray(ProductJson.MAX_RESPONSE_BYTES+1) {32}) }
        val text=bytes.toString(Charsets.UTF_8)
        assertThrows(IOException::class.java) { ProductJson.decode(text.replaceFirst("\"invoice\": {", "\"invoice\": null, \"invoice\": {").toByteArray()) }
        val root=JSONObject(text);root.getJSONObject("run").remove("invoice")
        assertThrows(IOException::class.java) { ProductJson.decode(root.toString().toByteArray()) }
    }
}
