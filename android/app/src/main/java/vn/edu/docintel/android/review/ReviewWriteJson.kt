package vn.edu.docintel.android.review

import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.text.withinCodePointLimit

/** Shared strict UTF-8 writer for both versioned review request paths. */
internal object ReviewWriteJson {
    fun value(value: DocumentValue): String = when (value) {
        DocumentValue.Missing -> "null"
        is DocumentValue.Integer -> value.number.toString()
        is DocumentValue.Text -> { require(value.text.withinCodePointLimit(16_000)); quoted(value.text) }
    }
    fun bounded(text: String) = text.toByteArray(Charsets.UTF_8).also { require(it.size <= ReviewRequests.MAX_BYTES) }
    fun quoted(text: String): String = buildString {
        append('"')
        var index = 0
        while (index < text.length) {
            val char = text[index++]
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char.code < 32 -> append("\\u" + char.code.toString(16).padStart(4, '0'))
                char.isHighSurrogate() -> {
                    require(index < text.length && text[index].isLowSurrogate())
                    append(char); append(text[index++])
                }
                char.isLowSurrogate() -> throw IllegalArgumentException("Invalid review text encoding")
                else -> append(char)
            }
        }
        append('"')
    }
}
