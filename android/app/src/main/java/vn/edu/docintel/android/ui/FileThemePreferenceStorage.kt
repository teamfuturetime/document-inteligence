package vn.edu.docintel.android.ui

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** App-private, bounded UTF8 value only. No URI/session/document data. */
class FileThemePreferenceStorage(root: File) : ThemePreferenceStorage {
    private val base = File(root, "theme-preference/mode")
    private val atomic = AtomicFile(base)

    override fun read(): String? = try {
        atomic.openRead().use { input ->
            val buffer = ByteArray(65)
            var size = 0
            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                size += count
            }
            if (size > 64) "invalid-oversized-value" else String(buffer, 0, size, Charsets.UTF_8)
        }
    } catch (failure: FileNotFoundException) {
        if (base.exists() || File(base.path + ".bak").exists()) throw failure
        null
    }

    override fun write(value: String) {
        require(ThemePreference.entries.any { it.storageValue == value })
        val output = atomic.startWrite()
        try {
            output.write(value.toByteArray(Charsets.UTF_8))
            output.fd.sync()
            atomic.finishWrite(output)
            if (read() != value) throw IOException("Theme preference write could not be verified")
        } catch (failure: Exception) {
            try { atomic.failWrite(output) } catch (cleanup: Exception) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }
}
