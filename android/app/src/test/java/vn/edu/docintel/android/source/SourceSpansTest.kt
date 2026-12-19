package vn.edu.docintel.android.source

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceSpansTest {
    private val p = sourceProduct()
    private val run get() = p.payload["run"] as Map<*, *>
    private val span get() = (run["spans"] as List<*>).first() as Map<*, *>
    private fun spans(items: List<*>) = SourceSpans.fromProduct(p.copy(payload = p.payload + ("run" to (run + ("spans" to items)))))

    @Test fun preservesFractionalCoordinatesAndReturnsAnImmutableIndexWithoutOcrText() {
        val result = spans(listOf(span + ("text" to "PRIVATE_CANARY")))
        assertEquals(10.5, result.getValue("s1").box.left, 0.0)
        assertFalse(result.toString().contains("PRIVATE_CANARY"))
        assertThrows(UnsupportedOperationException::class.java) { (result as MutableMap).clear() }
        assertTrue(spans(emptyList<Any>()).isEmpty())
    }
    @Test fun rejectsDuplicateMissingMultipageAndMalformedBoxes() {
        assertThrows(IOException::class.java) { spans(listOf(span, span)) }
        assertThrows(IOException::class.java) { spans(List(SourceSpans.MAX_SPANS + 1) { span }) }
        for (item in listOf(span - "span_id", span + ("page_index" to 1L), span - "box",
            span + ("box" to listOf(1L, 2L, 3L)), span + ("box" to listOf("1", 2L, 3L, 4L)),
            span + ("box" to listOf(1L, 2L, Double.NaN, 4L)))) {
            assertThrows(IOException::class.java) { spans(listOf(item)) }
        }
    }
}
