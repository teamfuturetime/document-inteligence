package vn.edu.docintel.android

/** Version shown in the support dialog, sourced from the installed build. */
data class AppVersion(val name: String, val code: Int) {
    init {
        require(name.isNotBlank()) { "Version name must not be blank" }
        require(code > 0) { "Version code must be positive" }
    }

    val display: String get() = "$name ($code)"
}
