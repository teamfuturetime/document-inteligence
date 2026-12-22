package vn.edu.docintel.android.review

import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/** Python's canonical date/datetime use the proleptic Gregorian calendar, including before 1582. */
internal object ExportDate {
    fun valid(text: String): Boolean {
        if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(text)) return false
        val year = text.substring(0, 4).toInt()
        if (year == 0) return false
        return try {
            GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT).apply {
                gregorianChange = Date(Long.MIN_VALUE)
                isLenient = false
                clear()
                set(year, text.substring(5, 7).toInt() - 1, text.substring(8, 10).toInt())
            }.timeInMillis
            true
        } catch (_: IllegalArgumentException) { false }
    }
}
