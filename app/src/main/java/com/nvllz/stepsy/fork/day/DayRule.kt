package com.nvllz.stepsy.fork.day

import com.nvllz.stepsy.util.Util
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * One logical day: [label] is its date, it covers wall-clock time from [startMs] up to [endMs]
 * (null while open). [startBy] is what ended the day before, when the sleep rule decided it.
 */
data class DayBounds(val label: LocalDate, val startMs: Long, val endMs: Long?, val startBy: DaySignal? = null) {
    operator fun contains(ms: Long) = ms >= startMs && (endMs == null || ms < endMs)
}

/** What started a day: the first real screen session, the first busy hour, or the fallback hour. */
enum class DaySignal {
    SCREEN, STEPS, CUTOFF;

    /** How the days table stores it. */
    val key: String get() = name.lowercase()

    companion object {
        fun of(key: String?): DaySignal? = entries.firstOrNull { it.key == key }
    }
}

/** Where the next day starts and what decided it. */
data class DayStart(val ms: Long, val by: DaySignal)

/**
 * The sleep-based day: a day runs from waking until the next sleep, worked out from wall-clock
 * hourly step counts. Pure functions; every rule threshold lives here.
 *
 * - An hour with fewer than [QUIET_STEPS] steps is quiet.
 * - A sleep is [MIN_SLEEP_HOURS] or more quiet hours in a row, counted from [SLEEP_FROM_HOUR] on
 *   the day's date onwards.
 * - The next day starts at the first hour with [QUIET_STEPS] or more steps right after a sleep,
 *   provided that hour is at or after [WAKE_FROM_HOUR] the next morning. A quiet evening before
 *   going out never ends the day that way.
 * - With no such hour by [FALLBACK_HOUR] the next day, the day rolls over at [FALLBACK_HOUR].
 */
object DayRule {
    const val QUIET_STEPS = 100
    const val MIN_SLEEP_HOURS = 3
    const val SLEEP_FROM_HOUR = 18
    const val WAKE_FROM_HOUR = 4
    const val FALLBACK_HOUR = 16
    const val BRIEF_SESSION_MINUTES = 5
    const val SESSION_JOIN_SECONDS = 60

    private const val HOUR_MS = 3_600_000L
    internal const val BRIEF_SESSION_MS = BRIEF_SESSION_MINUTES * 60_000L
    internal const val SESSION_JOIN_MS = SESSION_JOIN_SECONDS * 1_000L

    /** Hard stop for [walk], so a broken clock can't spin forever (about 30 years of days). */
    private const val MAX_DAYS = 11_000

    fun at(date: LocalDate, hour: Int, zone: ZoneId): Long =
        LocalDateTime.of(date, LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    fun hourStart(ms: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ms).atZone(zone).truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli()

    fun dateOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun hourOfDay(ms: Long, zone: ZoneId): Int = Instant.ofEpochMilli(ms).atZone(zone).hour

    /** When the day labelled [label] rolls over at the latest. */
    fun fallbackMs(label: LocalDate, zone: ZoneId): Long = at(label.plusDays(1), FALLBACK_HOUR, zone)

    /**
     * Start of the day after the one labelled [label] that began at [startMs], or null when that
     * day is still running at [nowMs]. [steps] gives the steps in the wall-clock hour starting at
     * the given millisecond; the running hour counts as waking as soon as it holds enough steps.
     */
    fun nextStart(label: LocalDate, startMs: Long, nowMs: Long, zone: ZoneId, steps: (Long) -> Int): Long? {
        if (nowMs < startMs) return null
        val sleepFrom = at(label, SLEEP_FROM_HOUR, zone)
        val wakeFrom = at(label.plusDays(1), WAKE_FROM_HOUR, zone)
        val fallback = fallbackMs(label, zone)
        var quiet = 0
        var hour = hourStart(startMs, zone)
        while (hour <= nowMs && hour < fallback) {
            if (steps(hour) >= QUIET_STEPS) {
                if (hour > startMs && hour >= wakeFrom && quiet >= MIN_SLEEP_HOURS) return hour
                quiet = 0
            } else if (hour >= sleepFrom) {
                quiet++
            }
            hour += HOUR_MS
        }
        return if (nowMs >= fallback) fallback else null
    }

    /**
     * Every day from the one labelled [label] that began at [startMs] through the one running at
     * [nowMs], in order. The last one is open (no end).
     */
    fun walk(label: LocalDate, startMs: Long, nowMs: Long, zone: ZoneId, steps: (Long) -> Int): List<DayBounds> {
        val days = ArrayList<DayBounds>()
        var currentLabel = label
        var currentStart = startMs
        while (days.size < MAX_DAYS) {
            val next = nextStart(currentLabel, currentStart, nowMs, zone, steps) ?: break
            days.add(DayBounds(currentLabel, currentStart, next))
            currentLabel = dateOf(next, zone)
            currentStart = next
        }
        days.add(DayBounds(currentLabel, currentStart, null))
        return days
    }

    /** Where the fixed-hour day labelled [label] starts with upstream's "day starts at" [dayStartHour]. */
    fun fixedStart(label: LocalDate, dayStartHour: Int, zone: ZoneId): Long =
        label.atStartOfDay().plusHours(Util.shiftOf(dayStartHour).toLong()).atZone(zone).toInstant().toEpochMilli()

    /** The fixed-hour label of [ms], the same as upstream's Util.labelWith. */
    fun fixedLabel(dayStartHour: Int, ms: Long, zone: ZoneId): LocalDate = LocalDate.parse(Util.labelWith(dayStartHour, ms, zone))

    /** Fixed-hour days from the one holding [fromMs] through the one holding [nowMs]; the last is open. */
    fun fixedDays(dayStartHour: Int, fromMs: Long, nowMs: Long, zone: ZoneId): List<DayBounds> {
        val first = fixedLabel(dayStartHour, fromMs, zone)
        val last = fixedLabel(dayStartHour, maxOf(fromMs, nowMs), zone)
        val days = ArrayList<DayBounds>()
        var label = first
        while (label <= last) {
            val end = if (label == last) null else fixedStart(label.plusDays(1), dayStartHour, zone)
            days.add(DayBounds(label, fixedStart(label, dayStartHour, zone), end))
            label = label.plusDays(1)
        }
        return days
    }
}
