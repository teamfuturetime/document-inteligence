package vn.edu.docintel.android.review

import vn.edu.docintel.android.upload.DocumentValue

/** Compare canonical values without coercing numbers, normalizing text or computing totals. */
internal object ExportScalar {
    enum class Kind { TEXT, MONEY, DECIMAL, TAX_INCLUDED, TIME }
    private val decimal = Regex("[0-9]{1,16}(?:\\.[0-9]{1,8})?")
    // Python's canonical time pattern uses Unicode decimal digits in the trailing positions.
    private val time = Regex("(?:[01]\\p{Nd}|2[0-3]):[0-5]\\p{Nd}")

    fun verify(raw: Any?, expected: DocumentValue, kind: Kind, nullable: Boolean = true) {
        if (raw == null) {
            checkWire(nullable && expected == DocumentValue.Missing)
            return
        }
        when (kind) {
            Kind.MONEY -> checkWire(raw is Long && raw in 0..9_007_199_254_740_991L && expected == DocumentValue.Integer(raw))
            else -> {
                val text = raw as? String ?: run { checkWire(false); return }
                checkWire(wellFormed(text) && expected == DocumentValue.Text(text))
                checkWire(when (kind) {
                    Kind.TEXT -> true
                    Kind.DECIMAL -> decimal.matches(text)
                    Kind.TAX_INCLUDED -> text in setOf("yes", "no")
                    Kind.TIME -> time.matches(text)
                    Kind.MONEY -> false
                })
            }
        }
    }

    private fun wellFormed(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val ch = text[index++]
            if (Character.isHighSurrogate(ch)) {
                if (index == text.length || !Character.isLowSurrogate(text[index++])) return false
            } else if (Character.isLowSurrogate(ch)) return false
        }
        return true
    }
}
