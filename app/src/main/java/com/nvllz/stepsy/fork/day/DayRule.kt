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
 *
 * Where the screen was being recorded the whole night ([ScreenTimeline.covered]), screen use
 * sharpens this:
 * - A sleep is [MIN_SLEEP_HOURS] or more with the screen off and every hour quiet, from
 *   [SLEEP_FROM_HOUR] on. A night out with the phone in a pocket has busy hours, so never counts.
 * - A screen session shorter than [BRIEF_SESSION_MINUTES] is a brief check (the time, a
 *   notification) and doesn't interrupt a sleep. Screen-on bursts less than
 *   [SESSION_JOIN_SECONDS] apart are one session, so reading in short bursts still counts.
 * - The next day starts at the hour of whichever comes first after a sleep, at or after
 *   [WAKE_FROM_HOUR]: the first real session or the first busy hour. A busy hour before
 *   [WAKE_FROM_HOUR] cancels the sleep as before; a real session then only ends that stretch of
 *   sleep, so a sleepless half hour at 03:00 doesn't push the new day to the fallback.
 * - [FALLBACK_HOUR] stays the hard limit.
 * Without that coverage (older history, service killed during the night) the step rule above applies.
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
    private const val MIN_SLEEP_MS = MIN_SLEEP_HOURS * HOUR_MS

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
     * [screen] adds screen use for nights it covers.
     */
    fun nextStart(
        label: LocalDate,
        startMs: Long,
        nowMs: Long,
        zone: ZoneId,
        steps: (Long) -> Int,
        screen: ScreenTimeline? = null,
    ): DayStart? {
        if (nowMs < startMs) return null
        if (screen != null && screen.spans.isNotEmpty()) {
            screenStart(label, startMs, nowMs, zone, steps, screen)?.let { return it.start }
        }
        return stepStart(label, startMs, nowMs, zone, steps)
    }

    private fun stepStart(label: LocalDate, startMs: Long, nowMs: Long, zone: ZoneId, steps: (Long) -> Int): DayStart? {
        val sleepFrom = at(label, SLEEP_FROM_HOUR, zone)
        val wakeFrom = at(label.plusDays(1), WAKE_FROM_HOUR, zone)
        val fallback = fallbackMs(label, zone)
        var quiet = 0
        var hour = hourStart(startMs, zone)
        while (hour <= nowMs && hour < fallback) {
            if (steps(hour) >= QUIET_STEPS) {
                if (hour > startMs && hour >= wakeFrom && quiet >= MIN_SLEEP_HOURS) return DayStart(hour, DaySignal.STEPS)
                quiet = 0
            } else if (hour >= sleepFrom) {
                quiet++
            }
            hour += HOUR_MS
        }
        return if (nowMs >= fallback) DayStart(fallback, DaySignal.CUTOFF) else null
    }

    /** The screen rule's answer; [start] is null while the day runs on. */
    private class Screened(val start: DayStart?)

    /** Something that shows you were up: a busy hour or a real screen session, [startMs] to [endMs]. */
    private class Awake(val startMs: Long, val endMs: Long, val busy: Boolean)

    /** The rule with screen use, or null when the screen wasn't recorded through the part that decides. */
    private fun screenStart(
        label: LocalDate,
        startMs: Long,
        nowMs: Long,
        zone: ZoneId,
        steps: (Long) -> Int,
        screen: ScreenTimeline,
    ): Screened? {
        val wakeFrom = at(label.plusDays(1), WAKE_FROM_HOUR, zone)
        val fallback = fallbackMs(label, zone)
        val from = maxOf(hourStart(startMs, zone), at(label, SLEEP_FROM_HOUR, zone))
        val limit = minOf(nowMs, fallback)
        if (limit <= from) return Screened(null)

        val awake = ArrayList<Awake>()
        var hour = from
        while (hour <= limit && hour < fallback) {
            if (steps(hour) >= QUIET_STEPS) awake.add(Awake(hour, hour + HOUR_MS, busy = true))
            hour += HOUR_MS
        }
        for (s in screen.sessions) {
            if (s.startMs > limit || s.startMs >= fallback) continue
            val end = minOf(s.endMs ?: nowMs, nowMs)
            if (end - s.startMs < BRIEF_SESSION_MS || end <= from) continue
            awake.add(Awake(maxOf(s.startMs, from), end, busy = false))
        }
        awake.sortWith(compareBy<Awake>({ it.startMs }, { !it.busy }))

        var slept = false
        var restFrom = from
        for (a in awake) {
            if (a.startMs - restFrom >= MIN_SLEEP_MS) slept = true
            val wake = hourStart(a.startMs, zone)
            if (slept && wake >= wakeFrom && wake > startMs) {
                if (!screen.covered(from, a.startMs)) return null
                val by = if (steps(wake) >= QUIET_STEPS) DaySignal.STEPS else DaySignal.SCREEN
                return Screened(DayStart(wake, by))
            }
            if (a.busy) slept = false
            restFrom = maxOf(restFrom, a.endMs)
        }
        if (nowMs >= fallback) {
            return if (screen.covered(from, fallback)) Screened(DayStart(fallback, DaySignal.CUTOFF)) else null
        }
        return if (screen.covered(from, nowMs)) Screened(null) else null
    }

    /**
     * Every day from the one labelled [label] that began at [startMs] (decided by [startBy])
     * through the one running at [nowMs], in order. The last one is open (no end).
     */
    fun walk(
        label: LocalDate,
        startMs: Long,
        nowMs: Long,
        zone: ZoneId,
        screen: ScreenTimeline? = null,
        startBy: DaySignal? = null,
        steps: (Long) -> Int,
    ): List<DayBounds> {
        val days = ArrayList<DayBounds>()
        var currentLabel = label
        var currentStart = startMs
        var currentBy = startBy
        while (days.size < MAX_DAYS) {
            val next = nextStart(currentLabel, currentStart, nowMs, zone, steps, screen) ?: break
            days.add(DayBounds(currentLabel, currentStart, next.ms, currentBy))
            currentLabel = dateOf(next.ms, zone)
            currentStart = next.ms
            currentBy = next.by
        }
        days.add(DayBounds(currentLabel, currentStart, null, currentBy))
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
