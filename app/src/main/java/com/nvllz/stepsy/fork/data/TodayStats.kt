package com.nvllz.stepsy.fork.data

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Stats for the Today screen, as pure functions over plain inputs: daily totals by date and
 * hourly slot arrays (24 slots, see Database.SLOT_COUNT). Slot arrays passed in here are in
 * display order, so slot 0 is the first hour of the logical day; [rotate] puts raw slots there.
 */
object TodayStats {
    /** An hour with at least this many steps counts as an active hour. */
    const val ACTIVE_HOUR_STEPS = 250

    /** How many weeks back [comparedToUsual] looks for the same weekday. */
    const val USUAL_WEEKS = 8

    /** Hours [align] lays out: from one morning to the hour at which a day ends at the latest. */
    const val ALIGNED_HOURS = 36

    /**
     * Days in a row that met the goal they had, counting back from today. Today counts only once
     * it has met the goal; until then the streak still runs through yesterday. 0 without a goal now.
     */
    fun goalStreak(totals: Map<LocalDate, Int>, today: LocalDate, goals: Goals): Int {
        if (goals.on(today) <= 0) return 0
        fun met(day: LocalDate) = goals.met(day, totals[day] ?: 0)
        var day = if (met(today)) today else today.minusDays(1)
        var streak = 0
        while (met(day)) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    /**
     * One day's steps per wall-clock hour (hour start in ms to steps) as slots counted from
     * [anchorMs], the same hour of the morning for every day compared. A day that started late
     * leaves its first slots empty, one that ran past the next morning fills slots after the 24th.
     * Anything before the anchor goes into the first slot, so by any later moment it is counted.
     */
    fun align(hours: Map<Long, Int>, anchorMs: Long): IntArray {
        val out = IntArray(ALIGNED_HOURS)
        for ((ms, steps) in hours) {
            out[Math.floorDiv(ms - anchorMs, 3_600_000L).coerceIn(0L, ALIGNED_HOURS - 1L).toInt()] += steps
        }
        return out
    }

    /** Hours with at least [threshold] steps. */
    fun activeHours(slots: IntArray, threshold: Int = ACTIVE_HOUR_STEPS): Int = slots.count { it >= threshold }

    /**
     * Raw slots are indexed by wall-clock hour. With a day that starts at [dayStartHour] (22, 23,
     * 0..4), display slot j holds wall hour (j + dayStartHour) % 24.
     */
    fun rotate(slots: IntArray, dayStartHour: Int): IntArray {
        val n = slots.size
        if (n == 0) return slots
        val shift = ((dayStartHour % n) + n) % n
        if (shift == 0) return slots.copyOf()
        return IntArray(n) { j -> slots[(j + shift) % n] }
    }

    /** Display minute of the day for a wall-clock [wallMinute], with the day starting at [dayStartHour]. */
    fun displayMinute(wallMinute: Int, dayStartHour: Int): Int =
        ((wallMinute - dayStartHour * 60) % MINUTES_PER_DAY + MINUTES_PER_DAY) % MINUTES_PER_DAY

    /** Steps up to [minute] into the day: every hour before it, plus the elapsed share of the current hour. */
    fun stepsBy(slots: IntArray, minute: Int): Double {
        val hour = (minute / 60).coerceIn(0, slots.size)
        var sum = 0.0
        for (i in 0 until hour) sum += slots[i]
        if (hour < slots.size) sum += slots[hour] * ((minute % 60) / 60.0)
        return sum
    }

    /** Steps by this point today against a usual day of the same weekday. */
    data class Usual(val today: Int, val usual: Int, val days: Int) {
        val delta: Int get() = today - usual
    }

    /**
     * Compares today's steps up to [minute] with the average of the same weekday over the last
     * [USUAL_WEEKS] weeks. Only past days with hourly data count. Null without any such day.
     *
     * Today's slot for the current hour holds the steps so far, so today sums its slots through
     * that hour; past days get the elapsed share of that hour.
     */
    fun comparedToUsual(
        todaySlots: IntArray,
        history: Map<LocalDate, IntArray>,
        today: LocalDate,
        minute: Int,
    ): Usual? {
        val days = usualDays(history, today)
        if (days.isEmpty()) return null
        val hour = (minute / 60).coerceIn(0, todaySlots.size - 1)
        var todayBy = 0
        for (i in 0..hour) todayBy += todaySlots[i]
        val usual = days.map { stepsBy(it, minute) }.average()
        return Usual(todayBy, usual.roundToInt(), days.size)
    }

    /** The same weekday's hourly slots over the last [USUAL_WEEKS] weeks, days without steps left out. */
    fun usualDays(history: Map<LocalDate, IntArray>, today: LocalDate): List<IntArray> =
        (1..USUAL_WEEKS).mapNotNull { week ->
            history[today.minusWeeks(week.toLong())]?.takeIf { slots -> slots.any { it > 0 } }
        }

    /**
     * The minute of the day when today reaches [goal] if the rest of it goes like a usual day of this
     * weekday: today's [stepsNow] plus what a usual day adds after [minute]. Checked every
     * [ETA_STEP_MINUTES]. Null when the goal is already met, there is no goal or usual day, or a
     * usual day wouldn't get there before the day ends.
     */
    fun goalEta(stepsNow: Int, usual: List<IntArray>, minute: Int, goal: Int): Int? {
        if (goal <= 0 || stepsNow >= goal || usual.isEmpty()) return null
        val base = usual.map { stepsBy(it, minute) }.average()
        var m = minute
        while (m <= usual.maxOf { it.size } * 60) {
            if (stepsNow + usual.map { stepsBy(it, m) }.average() - base >= goal) return m
            m += ETA_STEP_MINUTES
        }
        return null
    }

    /**
     * Running totals of usual days along a chart: point k is k hours into it. The band spans the
     * middle half of the days, [average] runs through it.
     */
    class UsualCurve(val average: FloatArray, val low: FloatArray, val high: FloatArray) {
        override fun equals(other: Any?) = other is UsualCurve && average.contentEquals(other.average) &&
            low.contentEquals(other.low) && high.contentEquals(other.high)

        override fun hashCode() = (average.contentHashCode() * 31 + low.contentHashCode()) * 31 + high.contentHashCode()
    }

    /** The curve for a chart of [hours] hours that starts [fromMinute] into the [usual] days. Null without such days. */
    fun usualCurve(usual: List<IntArray>, fromMinute: Int, hours: Int): UsualCurve? {
        if (usual.isEmpty()) return null
        val points = (0..hours).map { h -> usual.map { stepsBy(it, (fromMinute + h * 60).coerceAtLeast(0)) }.sorted() }
        return UsualCurve(
            average = FloatArray(hours + 1) { points[it].average().toFloat() },
            low = FloatArray(hours + 1) { quantile(points[it], 0.25) },
            high = FloatArray(hours + 1) { quantile(points[it], 0.75) },
        )
    }

    private fun quantile(sorted: List<Double>, q: Double): Float {
        val at = (sorted.size - 1) * q
        val below = sorted[at.toInt()]
        val above = sorted[minOf(at.toInt() + 1, sorted.lastIndex)]
        return (below + (above - below) * (at - at.toInt())).toFloat()
    }

    /** The highest total of any day before [today], null without one. */
    fun bestBefore(totals: Map<LocalDate, Int>, today: LocalDate): Int? =
        totals.filter { it.key < today && it.value > 0 }.values.maxOrNull()

    /** The 7-day average against the 30-day average, both over complete days before today. */
    data class Trend(val avg7: Int, val avg30: Int) {
        /** Change of the 7-day average against the 30-day one, in whole percent. */
        val percent: Int get() = if (avg30 <= 0) 0 else ((avg7 - avg30) * 100.0 / avg30).roundToInt()
    }

    /**
     * Averages over the days before today that have a total (days the app did not record are
     * skipped, not counted as zero). Null until the 30-day window holds [minDays] such days, since
     * a shorter history makes both averages the same thing.
     */
    fun averageTrend(totals: Map<LocalDate, Int>, today: LocalDate, minDays: Int = 8): Trend? {
        fun window(days: Int) = (1..days).mapNotNull { totals[today.minusDays(it.toLong())] }
        val week = window(7)
        val month = window(30)
        if (week.isEmpty() || month.size < minDays) return null
        return Trend(week.average().roundToInt(), month.average().roundToInt())
    }

    const val ETA_STEP_MINUTES = 5

    private const val MINUTES_PER_DAY = 24 * 60
}
