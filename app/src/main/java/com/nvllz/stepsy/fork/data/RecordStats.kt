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
    /** Null without a logged day last year by today's date. */
    val yearToDate: YearToDate? = null,
) {
    val goalHitRate: Int get() = TrendStats.goalHitRate(goalDays, daysTracked)
}

/** This year's steps so far against last year's by the same date, [lastEnd]. */
data class YearToDate(val thisYear: Long, val lastYear: Long, val lastEnd: LocalDate) {
    /** Change against last year in whole percent, null when last year had no steps. */
    val percent: Int? get() = if (lastYear <= 0) null else Math.round((thisYear - lastYear) * 100.0 / lastYear).toInt()
}

/** A walking route to measure lifetime distance against; [key] names its string. */
data class Route(val key: String, val km: Double)

/** [done] routes covered so far and the [next] one, null once all are done. */
data class Journey(val done: Int, val next: Route?)

object RecordStats {
    const val TOP_DAYS = 3
    const val MARATHON_KM = 42.195
    const val EARTH_KM = 40_075.0

    /**
     * Builds the records from [days] (date to steps; duplicates keep the higher count) and the
     * hourly slots in [hourly] (date to 24 hourly counts). Each day counts against the goal it had
     * in [goals]. Null without any day.
     */
    fun compute(
        days: List<Pair<LocalDate, Int>>,
        hourly: List<Pair<LocalDate, IntArray>>,
        goals: Goals,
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

            if (goals.met(d, v)) {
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
            goal = goals.current,
            goalDays = goalDays,
            bestDay = top.firstOrNull(),
            bestWeek = bestWeek,
            bestMonth = bestMonth,
            bestYear = bestYear,
            bestHour = bestHour,
            currentStreak = currentStreak(byDate, goals, today),
            longestStreak = longest,
            topDays = top,
            yearToDate = yearToDate(byDate, today),
        )
    }

    /** Goal days in a row ending today, or yesterday when today hasn't reached the goal yet. */
    fun currentStreak(days: Map<LocalDate, Int>, goals: Goals, today: LocalDate): Streak? {
        if (goals.current <= 0) return null
        fun met(d: LocalDate) = goals.met(d, days[d] ?: -1)
        val end = when {
            met(today) -> today
            met(today.minusDays(1)) -> today.minusDays(1)
            else -> return null
        }
        var start = end
        while (met(start.minusDays(1))) start = start.minusDays(1)
        return Streak((end.toEpochDay() - start.toEpochDay() + 1).toInt(), start, end)
    }

    /**
     * This year from 1 January through [today] against last year through the same date (28
     * February stands in for a leap day). Null when last year has no logged day in that stretch.
     */
    fun yearToDate(days: Map<LocalDate, Int>, today: LocalDate): YearToDate? {
        val lastEnd = today.minusYears(1)
        fun sum(from: LocalDate, to: LocalDate) =
            days.filter { it.key >= from && it.key <= to && it.value >= 0 }.values.map { it.toLong() }
        val last = sum(LocalDate.of(lastEnd.year, 1, 1), lastEnd)
        if (last.isEmpty()) return null
        return YearToDate(sum(LocalDate.of(today.year, 1, 1), today).sum(), last.sum(), lastEnd)
    }

    /** Where [km] gets you along [JOURNEYS]: how many are done and the next one, if any. */
    fun journey(km: Double): Journey {
        val done = JOURNEYS.count { km >= it.km }
        return Journey(done, JOURNEYS.getOrNull(done))
    }

    /** Walking routes and distances, shortest first, by their usual length in kilometres. */
    val JOURNEYS = listOf(
        Route("west_highland_way", 154.0),
        Route("camino_frances", 780.0),
        Route("te_araroa", 3_000.0),
        Route("appalachian_trail", 3_524.0),
        Route("pacific_crest_trail", 4_265.0),
        Route("earth", EARTH_KM),
        Route("moon", 384_400.0),
    )

    /** Kilometres walked for [steps] at a step length in centimetres. */
    fun km(steps: Long, stepLengthCm: Float): Double = steps * stepLengthCm.toDouble() / 100_000.0

    fun marathons(km: Double): Double = km / MARATHON_KM

    /** How many times around the Earth at the equator, 1.0 being one full lap. */
    fun earthLaps(km: Double): Double = km / EARTH_KM
}
