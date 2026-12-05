package vn.edu.docintel.android.session

import android.util.JsonReader
import java.io.IOException
import java.io.StringReader
import org.junit.Assert.*
import org.junit.Test

class SessionJsonTest {
    private val codec = SessionJson()
    private val owner = "a".repeat(32)
    private val csrf = "b".repeat(43)
    private fun decode(value: String) = codec.decodeSession(value.toByteArray())
    private fun state(user: String = "null", token: String = "null") =
        """{"mode":"session","user":$user,"csrf_token":$token}"""

    @Test fun decodesAnonymousAndAuthenticatedBackendStates() {
        assertNull(decode(state()).userId)
        val user = """{"id":"$owner","username":"alpha"}"""
        assertEquals(owner, decode(state(user, "\"$csrf\"")).userId)
        assertEquals("local", decode("""{"mode":"local","user":null,"csrf_token":null}""").mode)
    }

    @Test fun rejectsCoercionDuplicatesAndUnpairedIdentity() {
        for (invalid in listOf(
            """{"mode":1,"user":null,"csrf_token":null}""",
            """{"mode":"session","mode":"local","user":null,"csrf_token":null}""",
            """{"mode":"session","user":null}""",
            state(token = "\"$csrf\""), state() + "{}",
            state("""{"id":"bad","username":"alpha"}""", "\"$csrf\""),
        )) assertThrows(IOException::class.java) { decode(invalid) }
    }

    @Test fun encodesUnicodeAndEscapesWithoutChangingCallerPassword() {
        val password = "mật-khẩu-\"\\😀".toCharArray()
        val encoded = codec.encodeLogin("alpha", password)
        JsonReader(StringReader(String(encoded, Charsets.UTF_8))).use {
            it.beginObject(); assertEquals("username", it.nextName()); assertEquals("alpha", it.nextString())
            assertEquals("password", it.nextName()); assertEquals(String(password), it.nextString()); it.endObject()
        }
        assertEquals("mật-khẩu-\"\\😀", String(password))
        assertThrows(IOException::class.java) { codec.encodeLogin("alpha", charArrayOf('\uD800')) }
    }

    @Test fun rejectsMalformedUtf8AndOversizedResponses() {
        assertThrows(IOException::class.java) { codec.decodeSession(byteArrayOf(0xC3.toByte(), 0x28)) }
        assertThrows(IOException::class.java) { codec.decodeSession(ByteArray(65_537)) }
    }
}
