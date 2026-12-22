package vn.edu.docintel.android.review

/** RAM-only capability for one explicit decision; never restores or serializes a draft. */
class InvoiceDiscardAction internal constructor(private val current: () -> Boolean, private val discard: () -> Unit) {
    private var consumed = false
    fun isCurrent() = !consumed && current()
    fun confirm() {
        val allowed = isCurrent()
        consumed = true
        if (allowed) discard()
    }
    fun cancel() { consumed = true }
}
