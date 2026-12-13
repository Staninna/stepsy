package com.nvllz.stepsy.fork.trends

import android.content.Context
import android.icu.text.DateIntervalFormat
import android.icu.text.DateTimePatternGenerator
import android.icu.util.DateInterval
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.text.NumberFormat
import java.text.FieldPosition
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Number and date formatting shared by the Trends and Records tabs. */
object StatsFormat {
    fun int(n: Long, locale: Locale = Locale.getDefault()): String = NumberFormat.getIntegerInstance(locale).format(n)
    fun int(n: Int, locale: Locale = Locale.getDefault()): String = int(n.toLong(), locale)

    /** 950, 9.5k, 12k, 1.2M: short enough to sit on a chart bar. */
    fun compact(n: Long, locale: Locale = Locale.getDefault()): String {
        val f = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1; minimumFractionDigits = 0 }
        return when {
            n < 1_000 -> int(n, locale)
            n < 10_000 -> f.format(n / 1_000.0) + "k"
            n < 1_000_000 -> int(Math.round(n / 1_000.0), locale) + "k"
            else -> f.format(n / 1_000_000.0) + "M"
        }
    }

    /** One decimal below 100, none above. */
    fun decimal(v: Double, locale: Locale = Locale.getDefault()): String =
        NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = if (v < 100) 1 else 0
            minimumFractionDigits = if (v < 100) 1 else 0
        }.format(v)

    fun percent(fraction: Double, locale: Locale = Locale.getDefault()): String =
        NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = if (fraction < 0.1) 1 else 0 }.format(fraction)

    /** Signed whole percent, "+12%" or "−8%". */
    fun signedPercent(percent: Int, locale: Locale = Locale.getDefault()): String {
        val p = NumberFormat.getPercentInstance(locale).format(percent / 100.0)
        return if (percent > 0) "+$p" else p
    }

    /** "17:00" or "5 PM". */
    fun hour(hour: Int, is24: Boolean, locale: Locale = Locale.getDefault()): String =
        java.time.LocalTime.of(hour % 24, 0).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h a", locale))
}

/** Formats dates with the user's date format, the way upstream's screens do. */
class StatsDates(pattern: String, private val locale: Locale, private val today: LocalDate) {
    private val user = runCatching { SimpleDateFormat(pattern, locale) }.getOrElse { SimpleDateFormat("yyyy-MM-dd", locale) }
    private val patterns = DateTimePatternGenerator.getInstance(locale)
    private fun best(skeleton: String) = DateTimeFormatter.ofPattern(patterns.getBestPattern(skeleton), locale)
    private val dayMonth = best("dMMM")
    private val dayMonthYear = best("dMMMy")
    private val weekdayDayMonth = best("EEEdMMM")
    private val weekdayDayMonthYear = best("EEEdMMMy")
    private val monthYear = best("LLLLy")
    private val monthOnly = DateTimeFormatter.ofPattern("LLLL", locale)

    fun user(d: LocalDate): String = user.format(Date(millis(d)))
    fun short(d: LocalDate): String = (if (d.year == today.year) dayMonth else dayMonthYear).format(d)
    /** "Wed, 4 Mar", with the year when it isn't this year. */
    fun withWeekday(d: LocalDate): String = (if (d.year == today.year) weekdayDayMonth else weekdayDayMonthYear).format(d)
    fun month(d: LocalDate): String = (if (d.year == today.year) monthOnly else monthYear).format(d).cap()
    fun monthYear(d: LocalDate): String = monthYear.format(d).cap()
    private val intervalShort = DateIntervalFormat.getInstance("MMMd", locale)
    private val intervalLong = DateIntervalFormat.getInstance("yMMMd", locale)

    /** "Mar 9 – 15", "Nov 24 – Dec 1, 2025": the year only when it isn't this year. */
    fun range(a: LocalDate, b: LocalDate): String {
        if (a == b) return short(a)
        val f = if (a.year == today.year && b.year == today.year) intervalShort else intervalLong
        return f.format(DateInterval(millis(a), millis(b)), StringBuffer(), FieldPosition(0)).toString()
    }

    private fun millis(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun String.cap() = replaceFirstChar { it.titlecase(locale) }
}

@Composable
fun rememberStatsDates(pattern: String, today: LocalDate): StatsDates {
    val locale = LocalConfiguration.current.locales[0]
    return remember(pattern, locale, today) { StatsDates(pattern, locale, today) }
}

@Composable
fun rememberIs24Hour(): Boolean {
    val ctx: Context = LocalContext.current
    return remember(ctx) { DateFormat.is24HourFormat(ctx) }
}
