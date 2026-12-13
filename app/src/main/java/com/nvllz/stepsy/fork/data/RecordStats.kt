package com.nvllz.stepsy.fork.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class DayBest(val date: LocalDate, val steps: Int)

/** A best week, month or year: the calendar range it covers and its total. */
data class RangeBest(val start: LocalDate, val end: LocalDate, val steps: Long)

/** A best single clock hour: date, hour of day (0..23) and its steps. */
data class HourBest(val date: LocalDate, val hour: Int, val steps: Int)

data class Streak(val days: Int, val start: LocalDate, val end: LocalDate)

/** Everything the Records tab shows, computed from the day history and the hourly slots. */
data class Records(
    val firstDate: LocalDate,
    val totalSteps: Long,
    val daysTracked: Int,
    val avgPerDay: Int,
    val goal: Int,
    val goalDays: Int,
    val bestDay: DayBest?,
    val bestWeek: RangeBest?,
    val bestMonth: RangeBest?,
    val bestYear: RangeBest?,
    val bestHour: HourBest?,
    /** Goal days in a row up to today, or up to yesterday while today is still short of the goal. */
    val currentStreak: Streak?,
    val longestStreak: Streak?,
    val topDays: List<DayBest>,
) {
    val goalHitRate: Int get() = TrendStats.goalHitRate(goalDays, daysTracked)
}

object RecordStats {
    const val TOP_DAYS = 5
    const val MARATHON_KM = 42.195
    const val EARTH_KM = 40_075.0

    /**
     * Builds the records from [days] (date to steps; duplicates keep the higher count) and the
     * hourly slots in [hourly] (date to 24 hourly counts). Null without any day.
     */
    fun compute(
        days: List<Pair<LocalDate, Int>>,
        hourly: List<Pair<LocalDate, IntArray>>,
        goal: Int,
        firstDow: DayOfWeek,
        today: LocalDate,
    ): Records? {
        val byDate = java.util.TreeMap<LocalDate, Int>()
        for ((d, v) in days) {
            if (v < 0) continue
            val prev = byDate[d]
            if (prev == null || v > prev) byDate[d] = v
        }
        if (byDate.isEmpty()) return null

        var total = 0L
        var goalDays = 0
        val weeks = LinkedHashMap<LocalDate, Long>()
        val months = LinkedHashMap<YearMonth, Long>()
        val years = LinkedHashMap<Int, Long>()
        var longest: Streak? = null
        var runStart: LocalDate? = null
        var runLen = 0
        var prev: LocalDate? = null
        for ((d, v) in byDate) {
            total += v
            val ws = d.with(TemporalAdjusters.previousOrSame(firstDow))
            weeks[ws] = (weeks[ws] ?: 0L) + v
            val ym = YearMonth.from(d)
            months[ym] = (months[ym] ?: 0L) + v
            years[d.year] = (years[d.year] ?: 0L) + v

            if (goal > 0 && v >= goal) {
                goalDays++
                if (runLen > 0 && prev != null && d == prev.plusDays(1)) runLen++ else { runLen = 1; runStart = d }
                if (runLen > (longest?.days ?: 0)) longest = Streak(runLen, runStart!!, d)
            } else {
                runLen = 0
            }
            prev = d
        }

        val top = byDate.entries.filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<LocalDate, Int>> { it.value }.thenBy { it.key })
            .take(TOP_DAYS).map { DayBest(it.key, it.value) }

        val bestWeek = weeks.entries.filter { it.value > 0 }.maxByOrNull { it.value }
            ?.let { RangeBest(it.key, it.key.plusDays(6), it.value) }
        val bestMonth = months.entries.filter { it.value > 0 }.maxByOrNull { it.value }
            ?.let { RangeBest(it.key.atDay(1), it.key.atEndOfMonth(), it.value) }
        val bestYear = years.entries.filter { it.value > 0 }.maxByOrNull { it.value }
            ?.let { RangeBest(LocalDate.of(it.key, 1, 1), LocalDate.of(it.key, 12, 31), it.value) }

        var bestHour: HourBest? = null
        for ((d, slots) in hourly) {
            for (h in 0 until minOf(24, slots.size)) {
                val v = slots[h]
                if (v > 0 && (bestHour == null || v > bestHour.steps)) bestHour = HourBest(d, h, v)
            }
        }

        return Records(
            firstDate = byDate.firstKey(),
            totalSteps = total,
            daysTracked = byDate.size,
            avgPerDay = (total / byDate.size).toInt(),
            goal = goal,
            goalDays = goalDays,
            bestDay = top.firstOrNull(),
            bestWeek = bestWeek,
            bestMonth = bestMonth,
            bestYear = bestYear,
            bestHour = bestHour,
            currentStreak = currentStreak(byDate, goal, today),
            longestStreak = longest,
            topDays = top,
        )
    }

    /** Goal days in a row ending today, or yesterday when today hasn't reached the goal yet. */
    fun currentStreak(days: Map<LocalDate, Int>, goal: Int, today: LocalDate): Streak? {
        if (goal <= 0) return null
        fun met(d: LocalDate) = (days[d] ?: -1) >= goal
        val end = when {
            met(today) -> today
            met(today.minusDays(1)) -> today.minusDays(1)
            else -> return null
        }
        var start = end
        while (met(start.minusDays(1))) start = start.minusDays(1)
        return Streak((end.toEpochDay() - start.toEpochDay() + 1).toInt(), start, end)
    }

    /** Kilometres walked for [steps] at a step length in centimetres. */
    fun km(steps: Long, stepLengthCm: Float): Double = steps * stepLengthCm.toDouble() / 100_000.0

    fun marathons(km: Double): Double = km / MARATHON_KM

    /** How many times around the Earth at the equator, 1.0 being one full lap. */
    fun earthLaps(km: Double): Double = km / EARTH_KM
}
