package vn.edu.docintel.android.session

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.CodingErrorAction
import org.docintel.client.SessionCodec

/** Explicit mapping of backend domain auth, without coercing JSON numbers or booleans. */
class SessionJson : SessionCodec {
    override fun encodeLogin(username: String, password: CharArray): ByteArray {
        val output = ByteArrayOutputStream()
        val encoder = Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
        JsonWriter(OutputStreamWriter(output, encoder)).use { writer ->
            writer.beginObject()
            writer.name("username").value(username)
            writer.name("password").value(String(password))
            writer.endObject()
        }
        return output.toByteArray()
    }

    override fun decodeSession(json: ByteArray): SessionCodec.State = JsonContract.read(json) {
        var mode: String? = null
        var owner: String? = null
        var csrf: String? = null
        fields(setOf("mode", "user", "csrf_token")) { key ->
            when (key) {
                "mode" -> mode = text()
                "csrf_token" -> csrf = nullableText()
                "user" -> if (peek() == JsonToken.NULL) nextNull() else {
                    fields(setOf("id", "username")) { field ->
                        when (field) {
                            "id" -> owner = text()
                            "username" -> text()
                        }
                    }
                }
            }
        }
        SessionCodec.State(mode, owner, csrf)
    }
}

internal object JsonContract {
    fun <T> read(bytes: ByteArray, maxBytes: Int = 65_536, block: JsonReader.() -> T): T {
        if (bytes.isEmpty() || bytes.size > maxBytes) throw IOException("Invalid bounded JSON response")
        try {
            val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return JsonReader(InputStreamReader(ByteArrayInputStream(bytes), decoder)).use {
                val result = it.block()
                if (it.peek() != JsonToken.END_DOCUMENT) throw IOException("Trailing JSON response")
                result
            }
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid backend JSON contract")
        } catch (_: IllegalStateException) {
            throw IOException("Invalid backend JSON contract")
        }
    }
}

internal fun JsonReader.fields(
    required: Set<String>,
    optional: Set<String> = emptySet(),
    field: JsonReader.(String) -> Unit,
) {
    val seen = mutableSetOf<String>()
    beginObject()
    while (hasNext()) {
        val key = nextName()
        if ((key !in required && key !in optional) || !seen.add(key)) throw IOException("Unexpected or duplicate JSON field")
        field(key)
    }
    endObject()
    if (!seen.containsAll(required)) throw IOException("Missing backend JSON field")
}

internal fun JsonReader.text(): String {
    if (peek() != JsonToken.STRING) throw IOException("Expected JSON string")
    return nextString()
}

internal fun JsonReader.nullableText(): String? = if (peek() == JsonToken.NULL) {
    nextNull(); null
} else text()
