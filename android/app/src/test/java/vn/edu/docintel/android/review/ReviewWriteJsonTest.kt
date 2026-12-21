package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test

class ReviewWriteJsonTest {
    @Test fun byteBudgetIncludesEscapedControlCharactersAndMultibyteText() {
        val unicode=String(Character.toChars(0x1f600))
        assertEquals(4,unicode.toByteArray(Charsets.UTF_8).size)
        val quoted=ReviewWriteJson.quoted("\n"+unicode)
        assertEquals(12,quoted.toByteArray(Charsets.UTF_8).size)
        assertEquals(65536,ReviewWriteJson.bounded("a".repeat(65536)).size)
        assertThrows(IllegalArgumentException::class.java){ReviewWriteJson.bounded("a".repeat(65537))}
    }
    @Test fun invalidSurrogatesNeverBecomeReplacementBytes() {
        for (bad in listOf("\uD800","\uDC00","\uD800x")) {
            assertThrows(IllegalArgumentException::class.java){ReviewWriteJson.quoted(bad)}
        }
    }
}
