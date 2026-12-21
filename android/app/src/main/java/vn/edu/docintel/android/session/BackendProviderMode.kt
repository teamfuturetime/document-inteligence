package vn.edu.docintel.android.session

import java.io.IOException

/** Backend contract identity only. Recognizing a profile never grants inference admission. */
internal object BackendProviderMode {
    private val supported = setOf("unconfigured", "fixture", "tesseract", "paddleocr")

    fun decode(value: String): String {
        if (value !in supported) throw IOException("Invalid backend provider mode")
        return value
    }
}
