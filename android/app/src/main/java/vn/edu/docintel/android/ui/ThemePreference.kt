package vn.edu.docintel.android.ui

enum class ThemePreference(val storageValue: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromStored(value: String?): ThemePreference = entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

enum class ThemePreferenceIssue { INVALID_VALUE, READ, WRITE }
data class ThemePreferenceRead(val preference: ThemePreference, val issue: ThemePreferenceIssue? = null)

/** One value only; implementations must not use session/document storage. */
interface ThemePreferenceStorage {
    fun read(): String?
    fun write(value: String)
}

class ThemePreferenceRepository(private val storage: ThemePreferenceStorage) {
    fun load(): ThemePreferenceRead = try {
        val value = storage.read()
        ThemePreferenceRead(ThemePreference.fromStored(value),
            if (value != null && ThemePreference.entries.none { it.storageValue == value }) ThemePreferenceIssue.INVALID_VALUE else null)
    } catch (_: Exception) {
        ThemePreferenceRead(ThemePreference.SYSTEM, ThemePreferenceIssue.READ)
    }

    fun save(preference: ThemePreference): Boolean = try {
        storage.write(preference.storageValue)
        true
    } catch (_: Exception) {
        false
    }
}
