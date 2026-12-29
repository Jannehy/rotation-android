package org.rotationmusic.app.core

import android.content.Context
import android.text.format.DateUtils
import org.rotationmusic.app.R
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Format {

    /** The words of the app's language, handed over when the app starts. */
    lateinit var words: Context

    /** "2 h 15 min", "3 d 4 h" – never "2 h 60 min". */
    fun duration(seconds: Int): String {
        var hours = seconds / 3600
        var minutes = Math.round((seconds % 3600) / 60f)
        if (minutes == 60) { hours += 1; minutes = 0 }
        return when {
            hours >= 24 -> words.getString(R.string.time_days, hours / 24, hours % 24)
            hours > 0 -> words.getString(R.string.time_hours, hours, minutes)
            else -> words.getString(R.string.time_minutes, minutes)
        }
    }

    private val whole = NumberFormat.getIntegerInstance()
    fun number(value: Int): String = synchronized(whole) { whole.format(value) }

    fun ago(timestamp: Long): String {
        val now = System.currentTimeMillis()
        if (now - timestamp * 1000 < 90_000) return words.getString(R.string.time_now)
        return DateUtils.getRelativeTimeSpanString(
            timestamp * 1000, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
    }

    private val dayShort = DateTimeFormatter.ofPattern("d. MMM")
    private val dayLong = DateTimeFormatter.ofPattern("EEE, d. MMMM")
    private val dayAndYear = DateTimeFormatter.ofPattern("d. MMM yyyy")

    fun day(iso: String, long: Boolean = false): String = try {
        LocalDate.parse(iso).format(if (long) dayLong else dayShort)
    } catch (e: Exception) {
        iso
    }

    fun date(timestamp: Long): String =
        Instant.ofEpochSecond(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(dayAndYear)

    fun hour(hour: Int): String = words.getString(R.string.time_hour, hour)

    /** Monday first, matching the server's week. */
    val weekdays: List<String> = (1..7).map {
        java.time.DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

    val months: List<String> = (1..12).map {
        java.time.Month.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

    fun plays(context: Context, count: Int): String =
        context.getString(R.string.plays_count, count)
}
