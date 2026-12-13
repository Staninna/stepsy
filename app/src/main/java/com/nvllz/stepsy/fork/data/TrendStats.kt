package com.nvllz.stepsy.fork.data

import com.nvllz.stepsy.util.Insight
import com.nvllz.stepsy.util.PeriodDelta
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/** Hour-of-day totals for a period, from the hourly slots of the days that have them. */
class HourProfile(
    /** Steps per clock hour, summed over [days]. */
    val totals: LongArray,
    /** Days with any hourly data. */
    val days: Int,
    /** Clock hour (0..23) with the most steps, null without hourly data. */
    val peakHour: Int?,
    /** Hours that reached [TrendStats.ACTIVE_HOUR_STEPS], summed over [days]. */
    val activeHours: Int,
) {
    val activeHoursPerDay: Float get() = if (days == 0) 0f else activeHours.toFloat() / days
    val isEmpty: Boolean get() = days == 0
}

/** Average steps on weekdays (Monday to Friday) and on weekends. */
data class WeekSplit(val weekday: Int, val weekend: Int)

/** When days started, as minutes after midnight: the average, earliest and latest, over [days] days. */
data class DayStarts(val average: Int, val earliest: Int, val latest: Int, val days: Int)

/** The vs-previous-period comparison split from the rest of upstream's insights. */
data class InsightSplit(val delta: PeriodDelta?, val same: Insight.SameAsPrevious?, val rest: List<Insight>)

/** Pure stats for the Trends tab on top of upstream's [com.nvllz.stepsy.util.ReportCompute]. */
object TrendStats {
    const val ACTIVE_HOUR_STEPS = 250
    private const val HOURS = 24

    /**
     * Average steps per weekday, indexed Monday = 0 to Sunday = 6. Only logged days (steps >= 0)
     * count; a weekday without any is -1.
     */
    fun weekdayAverages(days: Map<LocalDate, Int>): IntArray {
        val sums = LongArray(7)
        val counts = IntArray(7)
        for ((d, v) in days) {
            if (v < 0) continue
            val i = d.dayOfWeek.value - 1
            sums[i] += v.toLong()
            counts[i]++
        }
        return IntArray(7) { if (counts[it] == 0) -1 else (sums[it] / counts[it]).toInt() }
    }

    /** Rotates Monday-first [values] so the week starts on [firstDow]. */
    fun <T> fromFirstDay(values: List<T>, firstDow: DayOfWeek): List<T> {
        val shift = firstDow.value - 1
        return List(7) { values[(it + shift) % 7] }
    }

    /** Weekday index (Monday = 0) with the highest average, null when fewer than two weekdays have data. */
    fun bestWeekday(averages: IntArray): Int? {
        if (averages.count { it > 0 } < 2) return null
        return averages.indices.maxByOrNull { averages[it] }
    }

    /** Sums hourly slot arrays (24 per day). Days whose slots are all zero don't count. */
    fun hourProfile(slotDays: List<IntArray>, threshold: Int = ACTIVE_HOUR_STEPS): HourProfile {
        val totals = LongArray(HOURS)
        var days = 0
        var active = 0
        for (slots in slotDays) {
            if (slots.none { it > 0 }) continue
            days++
            for (h in 0 until minOf(HOURS, slots.size)) {
                totals[h] += slots[h].toLong()
                if (slots[h] >= threshold) active++
            }
        }
        val peak = if (days == 0) null else totals.indices.maxByOrNull { totals[it] }?.takeIf { totals[it] > 0 }
        return HourProfile(totals, days, peak, active)
    }

    /** Share of logged days that reached the goal, in whole percent. */
    fun goalHitRate(goalDays: Int, logged: Int): Int =
        if (logged <= 0) 0 else (goalDays * 100f / logged).roundToInt().coerceIn(0, 100)

    /**
     * Heat for a calendar cell: steps as a fraction of the goal, or of the period's best day when
     * there is no goal. 0 for no steps, capped at 1.
     */
    fun heat(steps: Int, goal: Int, best: Int): Float {
        if (steps <= 0) return 0f
        val ref = if (goal > 0) goal else best
        if (ref <= 0) return 0f
        return (steps.toFloat() / ref).coerceIn(0f, 1f)
    }

    /** Shares of each part of [steps] that sum to 1, all zero when there are no steps. */
    fun shares(steps: LongArray): FloatArray {
        val total = steps.sum()
        return FloatArray(steps.size) { if (total == 0L) 0f else steps[it].toFloat() / total }
    }

    /** The middle of the logged days (steps >= 0), averaging the two middle ones for an even count. */
    fun median(days: Map<LocalDate, Int>): Int? {
        val sorted = days.values.filter { it >= 0 }.sorted()
        if (sorted.isEmpty()) return null
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else ((sorted[mid - 1].toLong() + sorted[mid]) / 2).toInt()
    }

    /** Weekday against weekend averages over logged days; null unless both have a day. */
    fun weekSplit(days: Map<LocalDate, Int>): WeekSplit? {
        val (weekend, weekday) = days.filter { it.value >= 0 }.entries
            .partition { it.key.dayOfWeek == DayOfWeek.SATURDAY || it.key.dayOfWeek == DayOfWeek.SUNDAY }
        if (weekend.isEmpty() || weekday.isEmpty()) return null
        return WeekSplit(weekday.map { it.value }.average().roundToInt(), weekend.map { it.value }.average().roundToInt())
    }

    /**
     * The period's total by [end] if every day after today goes like the average of the complete
     * days before today. Today counts at least that average, since it is still running. Null
     * without a complete day, or when the period doesn't hold today.
     */
    fun projection(days: Map<LocalDate, Int>, start: LocalDate, end: LocalDate, today: LocalDate): Long? {
        if (today < start || today > end) return null
        val past = days.filter { it.key >= start && it.key < today && it.value >= 0 }.values
        if (past.isEmpty()) return null
        val avg = past.sum().toDouble() / past.size
        val left = end.toEpochDay() - today.toEpochDay()
        return (past.sum() + maxOf((days[today] ?: 0).toDouble(), avg) + avg * left).roundToInt().toLong()
    }

    /** Average, earliest and latest of [minutes] (minutes after midnight); null without any. */
    fun dayStarts(minutes: List<Int>): DayStarts? {
        if (minutes.isEmpty()) return null
        return DayStarts(minutes.average().roundToInt(), minutes.min(), minutes.max(), minutes.size)
    }

    /** Pulls the vs-previous comparison out of upstream's insights, so it can show as a chip. */
    fun splitInsights(insights: List<Insight>): InsightSplit {
        var delta: PeriodDelta? = null
        var same: Insight.SameAsPrevious? = null
        val rest = ArrayList<Insight>()
        for (i in insights) when (i) {
            is Insight.VsPrevious -> delta = i.delta
            is Insight.SameAsPrevious -> same = i
            else -> rest += i
        }
        return InsightSplit(delta, same, rest)
    }
}
