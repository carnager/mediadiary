package dev.mediadiary.app

import android.content.res.Resources
import java.io.IOException
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.WeekFields
import java.util.Locale

fun code(season: Int, number: Int) = "S%02dE%02d".format(Locale.ROOT, season, number)

fun parseDay(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

fun time(at: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(at), ZoneId.systemDefault())

/** Dates and numbers in the language of the interface. */
class Format(private val locale: Locale, private val res: Resources) {
    private val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    private val long = DateTimeFormatter.ofPattern(pattern("EEEEdMMMMy"), locale)
    private val short = DateTimeFormatter.ofPattern(pattern("dMMM"), locale)
    private val month = DateTimeFormatter.ofPattern("LLLL yyyy", locale)

    private fun pattern(skeleton: String) = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)

    fun number(n: Int): String = NumberFormat.getIntegerInstance(locale).format(n)
    fun date(day: LocalDate): String = medium.format(day)
    fun date(at: Long): String = date(time(at).toLocalDate())
    fun release(date: String): String = parseDay(date)?.let(::date).orEmpty()
    fun clock(at: Long): String = clock.format(time(at))
    fun stamp(at: Long): String = date(at) + ", " + clock(at)
    fun dayHead(day: LocalDate): String = long.format(day)
    fun month(day: LocalDate): String = month.format(day)
    fun shortDay(day: LocalDate): String = short.format(day)

    fun duration(minutes: Int): String {
        val days = minutes / 1440
        val hours = minutes / 60 % 24
        return when {
            days > 0 -> res.getString(R.string.days_hours, number(days), hours)
            hours > 0 -> res.getString(R.string.hours_minutes, hours, minutes % 60)
            else -> res.getString(R.string.minutes, minutes)
        }
    }

    fun range(range: Range): String {
        val day = parseDay(range.anchor)
        return when {
            day == null || range.period == "all" -> res.getString(R.string.all_time)
            range.period == "week" -> {
                val monday = day.with(WeekFields.ISO.dayOfWeek(), 1)
                res.getString(R.string.week_of, day.get(WeekFields.ISO.weekOfWeekBasedYear()), shortDay(monday), date(monday.plusDays(6)))
            }
            range.period == "month" -> month(day)
            else -> day.year.toString()
        }
    }

    fun error(e: Throwable): String = when {
        e is ApiException && e.code == 503 -> res.getString(R.string.error_tmdb)
        e is ApiException && e.code == 409 -> res.getString(R.string.error_duplicate)
        e is ApiException && e.code == 404 -> res.getString(R.string.error_not_found)
        e is ApiException -> e.message.orEmpty()
        e is NotMediadiary -> res.getString(R.string.error_server)
        e is IOException -> res.getString(R.string.error_offline)
        else -> e.message ?: e.toString()
    }
}

class NotMediadiary(cause: Throwable) : IOException("not a mediadiary server", cause)
