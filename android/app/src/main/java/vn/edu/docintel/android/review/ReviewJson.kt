package vn.edu.docintel.android.review

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import vn.edu.docintel.android.session.JsonContract
import vn.edu.docintel.android.upload.ProductJson

object ReviewJson {
    const val MAX_RESPONSE_BYTES = 2_097_152
    fun snapshot(bytes: ByteArray) = ReviewMapping.fromProduct(ProductJson.decode(bytes))
    fun export(bytes: ByteArray, expected: ReviewSnapshot) {
        ReviewExports.verify(objectRoot(bytes), expected)
    }
    private fun objectRoot(bytes: ByteArray) = JsonContract.read(bytes, MAX_RESPONSE_BYTES) {
        wireObject(value(0, intArrayOf(100_000)))
    }
    private fun JsonReader.value(depth: Int, budget: IntArray): Any? {
        checkWire(depth <= 48 && --budget[0] >= 0)
        return when (peek()) {
            JsonToken.NULL -> { nextNull(); null }
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.STRING -> nextString()
            JsonToken.NUMBER -> nextString().toLongOrNull() ?: throw IOException("Invalid export integer")
            JsonToken.BEGIN_ARRAY -> {
                beginArray(); val result = mutableListOf<Any?>()
                while (hasNext()) result.add(value(depth + 1, budget))
                endArray(); result
            }
            JsonToken.BEGIN_OBJECT -> {
                beginObject(); val result = linkedMapOf<String, Any?>()
                while (hasNext()) {
                    val name = nextName(); checkWire(!result.containsKey(name))
                    result[name] = value(depth + 1, budget)
                }
                endObject(); result
            }
            else -> throw IOException("Invalid export JSON")
        }
    }
}
