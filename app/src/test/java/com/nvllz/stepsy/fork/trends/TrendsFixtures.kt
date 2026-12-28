package com.nvllz.stepsy.fork.trends

import com.nvllz.stepsy.fork.data.TrendStats
import com.nvllz.stepsy.util.DayPartStats
import com.nvllz.stepsy.util.DaySeries
import com.nvllz.stepsy.util.ReportCompute
import com.nvllz.stepsy.util.ReportPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Deterministic fake history for the stats screenshot tests. */
object TrendsFixtures {
    val today: LocalDate = LocalDate.of(2026, 3, 11) // a Wednesday
    val first: LocalDate = LocalDate.of(2025, 2, 3)
    val prefs = StatsPrefs(
        firstDow = DayOfWeek.MONDAY, goal = 10_000, datePattern = "dd/MM/yyyy", hourlyOn = true,
        stepLengthCm = 72f, imperial = false, weightKg = 70f,
    )

    /** One value per day from [first] to [today]; a missing week in autumn, weekends higher. */
    fun series(scale: Int = 1): DaySeries {
        val rnd = Random(7)
        val n = ChronoUnit.DAYS.between(first, today).toInt() + 1
        val steps = IntArray(n) { i ->
            val d = first.plusDays(i.toLong())
            if (d >= LocalDate.of(2025, 10, 6) && d <= LocalDate.of(2025, 10, 12)) -1
            else {
                val base = if (d.dayOfWeek.value >= 6) 11_500 else 8_200
                ((base + rnd.nextInt(-4_500, 5_500)).coerceAtLeast(600)) * scale
            }
        }
        return DaySeries(first, steps)
    }

    fun slots(steps: Int, rnd: Random): IntArray {
        val shape = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.2, 1.4, 1.8, 0.6, 0.5, 0.7, 1.3, 0.8, 0.5, 0.6, 0.9, 1.6, 2.1, 1.2, 0.6, 0.3, 0.1, 0.0)
        val sum = shape.sum()
        return IntArray(24) { h -> (steps * shape[h] / sum * (0.7 + rnd.nextDouble() * 0.6)).toInt() }
    }

    fun data(period: ReportPeriod, series: DaySeries = series(), goal: Int = prefs.goal, hourly: Boolean = true): TrendsData {
        val report = ReportCompute.build(series, period, today, goal, prefs.firstDow)
        val days = HashMap<LocalDate, Int>()
        var d = period.start
        while (!d.isAfter(minOf(period.end, today))) {
            val v = series.stepsOn(d)
            if (v >= 0) days[d] = v
            d = d.plusDays(1)
        }
        val rnd = Random(3)
        val slotDays = if (hourly) days.values.map { slots(it, rnd) } else emptyList()
        val parts = LongArray(4)
        slotDays.forEach { s -> for (h in 0 until 24) parts[h / 6] += s[h].toLong() }
        return TrendsData(
            report = report,
            split = TrendStats.splitInsights(report.insights),
            days = days,
            weekdays = TrendStats.weekdayAverages(days),
            parts = DayPartStats(parts, if (hourly) slotDays.size else 0, days.size),
            hours = TrendStats.hourProfile(slotDays),
            distance = prefs.distance(report.totalSteps),
            kcal = prefs.kcal(report.totalSteps),
            median = TrendStats.median(days),
            weekSplit = TrendStats.weekSplit(days),
            projection = if (period.kind == com.nvllz.stepsy.util.ReportKind.CUSTOM) null else TrendStats.projection(days, period.start, period.end, today),
            dayStarts = if (hourly) TrendStats.dayStarts(days.keys.map { 360 + (it.toEpochDay() % 5).toInt() * 45 }) else null,
        )
    }

    fun state(period: ReportPeriod, data: TrendsData? = data(period), firstDate: LocalDate? = first) =
        TrendsState(prefs, firstDate, today, period, data)

    val noActions = TrendsActions({}, {}, { _, _ -> })
}
