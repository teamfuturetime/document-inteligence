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
    @Test fun androidReaderMapsCanonicalDetailAndKeepsLegacyInvoiceWritesClosed() {
        val bytes=fixture()
        val document=ProductJson.decode(bytes)
        assertNotNull(document.invoice)
        assertEquals(2,document.invoice!!.rows.size)
        assertEquals(DocumentValue.Text("1.5"),document.invoice.rows[0].values["quantity"])
        assertEquals(DocumentValue.Integer(0),document.invoice.rows[1].values["discount_amount"])
        val review=ReviewJson.snapshot(bytes)
        assertNotNull(review.invoice)
        assertTrue(ReviewUiState(snapshot=review,accessVerified=true).canConfirm)
        assertFalse(ReviewUiState(snapshot=review,accessVerified=true).canExport)
        assertThrows(IllegalArgumentException::class.java) { vn.edu.docintel.android.review.ReviewRequests.revision(review) }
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
    @Test fun rawAndReviewedUnicodeBoundariesSurviveTheAndroidJsonReader() {
        val supplementary=String(Character.toChars(0x20000))
        for (value in listOf("A".repeat(2048),supplementary.repeat(1500),supplementary.repeat(2048),"A".repeat(1024)+supplementary.repeat(1024))) {
            for (edited in listOf(false,true)) {
                val bytes=unicodeFixture(value,edited)
                val document=ProductJson.decode(bytes)
                val review=ReviewJson.snapshot(bytes)
                assertEquals(DocumentValue.Text(value),document.invoice!!.header["buyer_name"])
                assertEquals(document.invoice,review.invoice)
                assertFalse(ReviewUiState(snapshot=review,accessVerified=true).canExport)
            }
        }
    }
    @Test fun unicodeOver2048CodepointsStillFailsClosed() {
        for (value in listOf("A".repeat(2049),String(Character.toChars(0x20000)).repeat(2049))) {
            for (edited in listOf(false,true)) {
                val bytes=unicodeFixture(value,edited)
                assertThrows(IOException::class.java){ProductJson.decode(bytes)}
                assertThrows(IOException::class.java){ReviewJson.snapshot(bytes)}
            }
        }
    }
    private fun unicodeFixture(value:String,edited:Boolean):ByteArray {
        val root=JSONObject(String(fixture(),Charsets.UTF_8))
        if(edited) root.getJSONObject("review").getJSONObject("invoice_edits").getJSONObject("header")
            .put("buyer_name",JSONObject().put("is_reviewed",true).put("reviewed_value",value))
        else root.getJSONObject("run").getJSONObject("invoice").getJSONObject("header")
            .put("buyer_name",JSONObject().put("raw_value",value).put("normalized_value",value).put("observation","found"))
        return root.toString().toByteArray(Charsets.UTF_8)
    }
}
