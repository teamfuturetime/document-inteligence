package vn.edu.docintel.android.documents

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductJson

/** Android JsonReader path shared by detail and library; no new permissive JSON parser. */
class ProductObjectReaderTest {
    @Test fun preservesNumbersNullAndUnicodeInAnImmutableObject() {
        val result = ProductJson.objectResponse("""{"name":"Hóa đơn","n":0,"score":0.25,"deleted":null,"rows":[]}""".toByteArray())
        assertEquals("Hóa đơn", result["name"]); assertEquals(0L, result["n"])
        assertEquals(0.25, result["score"]); assertTrue(result.containsKey("deleted")); assertNull(result["deleted"])
        assertThrows(UnsupportedOperationException::class.java) { (result as MutableMap).clear() }
    }
    @Test fun duplicateKeysTrailingValuesExcessDepthAndMalformedUtf8StayRejected() {
        val cases = listOf(
            """{"total":1,"total":2}""".toByteArray(), "{} {}".toByteArray(), "[]".toByteArray(),
            ("{\"x\":" + "[".repeat(50) + "0" + "]".repeat(50) + "}").toByteArray(),
            byteArrayOf(123, 34, 120, 34, 58, 34, 195.toByte(), 40, 34, 125),
        )
        for (raw in cases) assertThrows(IOException::class.java) { ProductJson.objectResponse(raw) }
    }
}
