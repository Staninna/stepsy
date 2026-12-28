package com.nvllz.stepsy.fork.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecordStatsTest {
    private val today = LocalDate.of(2026, 3, 11) // a Wednesday
    private fun d(s: String) = LocalDate.parse(s)

    private fun compute(days: List<Pair<String, Int>>, goal: Int = 10_000, hourly: List<Pair<LocalDate, IntArray>> = emptyList()) =
        RecordStats.compute(days.map { d(it.first) to it.second }, hourly, Goals.of(goal), DayOfWeek.MONDAY, today)

    @Test fun emptyHistoryHasNoRecords() {
        assertNull(compute(emptyList()))
    }

    @Test fun totalsAverageAndGoalRate() {
        val r = compute(listOf("2026-03-01" to 4_000, "2026-03-02" to 12_000, "2026-03-03" to 11_000, "2026-03-04" to 0))!!
        assertEquals(27_000L, r.totalSteps)
        assertEquals(4, r.daysTracked)
        assertEquals(6_750, r.avgPerDay)
        assertEquals(2, r.goalDays)
        assertEquals(50, r.goalHitRate)
        assertEquals(d("2026-03-01"), r.firstDate)
    }

    @Test fun duplicateDatesKeepTheHigherCount() {
        val r = compute(listOf("2026-03-01" to 4_000, "2026-03-01" to 6_000))!!
        assertEquals(6_000L, r.totalSteps)
        assertEquals(1, r.daysTracked)
    }

    @Test fun bestWeekFollowsTheFirstDayOfWeek() {
        // Sun 1 Mar belongs to the week of Mon 23 Feb; Mon 2 and Tue 3 to the week of 2 Mar.
        val r = compute(listOf("2026-03-01" to 9_000, "2026-03-02" to 5_000, "2026-03-03" to 5_000))!!
        assertEquals(RangeBest(d("2026-03-02"), d("2026-03-08"), 10_000), r.bestWeek)
        val sunday = RecordStats.compute(
            listOf(d("2026-03-01") to 9_000, d("2026-03-02") to 5_000, d("2026-03-03") to 5_000),
            emptyList(), Goals.of(10_000), DayOfWeek.SUNDAY, today,
        )!!
        assertEquals(RangeBest(d("2026-03-01"), d("2026-03-07"), 19_000), sunday.bestWeek)
    }

    @Test fun bestMonthAndYear() {
        val r = compute(listOf("2025-12-30" to 30_000, "2026-01-05" to 10_000, "2026-01-06" to 10_000, "2026-02-01" to 25_000))!!
        assertEquals(RangeBest(d("2025-12-01"), d("2025-12-31"), 30_000), r.bestMonth)
        assertEquals(RangeBest(d("2026-01-01"), d("2026-12-31"), 45_000), r.bestYear)
        assertEquals(DayBest(d("2025-12-30"), 30_000), r.bestDay)
    }

    @Test fun topFiveDaysInOrderWithTiesByDate() {
        val days = (1..8).map { "2026-02-0$it" to it * 1_000 } + ("2026-01-01" to 8_000)
        val r = compute(days)!!
        assertEquals(
            listOf(d("2026-01-01"), d("2026-02-08"), d("2026-02-07"), d("2026-02-06"), d("2026-02-05")),
            r.topDays.map { it.date },
        )
    }

    @Test fun longestStreakNeedsConsecutiveDates() {
        val r = compute(
            listOf(
                "2026-02-01" to 10_000, "2026-02-02" to 10_000, // gap on the 3rd
                "2026-02-04" to 11_000, "2026-02-05" to 12_000, "2026-02-06" to 10_500,
                "2026-02-07" to 3_000,
            ),
        )!!
        assertEquals(Streak(3, d("2026-02-04"), d("2026-02-06")), r.longestStreak)
    }

    @Test fun currentStreakCountsYesterdayWhileTodayIsShort() {
        val days = mapOf(d("2026-03-08") to 10_000, d("2026-03-09") to 10_000, d("2026-03-10") to 12_000, today to 2_000)
        val goals = Goals.of(10_000)
        assertEquals(Streak(3, d("2026-03-08"), d("2026-03-10")), RecordStats.currentStreak(days, goals, today))
        val withToday = days + (today to 10_000)
        assertEquals(Streak(4, d("2026-03-08"), today), RecordStats.currentStreak(withToday, goals, today))
        val broken = days - d("2026-03-10")
        assertNull(RecordStats.currentStreak(broken, goals, today))
        assertNull(RecordStats.currentStreak(days, Goals.of(0), today))
    }

    @Test fun noGoalMeansNoStreaksOrGoalDays() {
        val r = compute(listOf("2026-03-01" to 12_000), goal = 0)!!
        assertNull(r.longestStreak)
        assertNull(r.currentStreak)
        assertEquals(0, r.goalDays)
    }

    @Test fun bestHourAcrossAllDays() {
        val a = IntArray(24).also { it[8] = 900; it[17] = 1_200 }
        val b = IntArray(24).also { it[7] = 1_500 }
        val r = compute(listOf("2026-03-01" to 5_000), hourly = listOf(d("2026-03-01") to a, d("2026-03-02") to b))!!
        assertEquals(HourBest(d("2026-03-02"), 7, 1_500), r.bestHour)
    }

    @Test fun distanceComparisons() {
        val km = RecordStats.km(100_000, 70f)
        assertEquals(70.0, km, 1e-9)
        assertEquals(70.0 / 42.195, RecordStats.marathons(km), 1e-9)
        assertEquals(0.5, RecordStats.earthLaps(20_037.5), 1e-9)
    }
}
