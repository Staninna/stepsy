package com.nvllz.stepsy.fork.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TodayStatsTest {
    private val today = LocalDate.of(2026, 12, 12) // a Saturday

    private fun days(vararg steps: Int): Map<LocalDate, Int> =
        steps.withIndex().associate { (i, s) -> today.minusDays(i.toLong()) to s }

    @Test fun streakCountsTodayOnlyOnceMet() {
        assertEquals(3, TodayStats.goalStreak(days(8_000, 9_000, 8_500, 4_000), today, 8_000))
        assertEquals(2, TodayStats.goalStreak(days(3_000, 9_000, 8_500, 4_000), today, 8_000))
    }

    @Test fun streakStopsAtMissingDay() {
        val totals = mapOf(today.minusDays(1) to 9_000, today.minusDays(3) to 9_000)
        assertEquals(1, TodayStats.goalStreak(totals, today, 8_000))
    }

    @Test fun streakIsZeroWithoutGoalOrHistory() {
        assertEquals(0, TodayStats.goalStreak(days(9_000, 9_000), today, 0))
        assertEquals(0, TodayStats.goalStreak(emptyMap(), today, 8_000))
        assertEquals(0, TodayStats.goalStreak(days(100, 7_999), today, 8_000))
    }

    @Test fun activeHoursUseThreshold() {
        val slots = IntArray(24).also { it[7] = 250; it[8] = 249; it[12] = 1_000; it[23] = 300 }
        assertEquals(3, TodayStats.activeHours(slots))
    }

    @Test fun rotateMovesDayStartToSlotZero() {
        val raw = IntArray(24) { it }
        assertEquals(22, TodayStats.rotate(raw, 22)[0])
        assertEquals(21, TodayStats.rotate(raw, 22)[23])
        assertEquals(4, TodayStats.rotate(raw, 4)[0])
        assertEquals(0, TodayStats.rotate(raw, 0)[0])
    }

    @Test fun displayMinuteFollowsDayStart() {
        assertEquals(30, TodayStats.displayMinute(22 * 60 + 30, 22))
        assertEquals(14 * 60, TodayStats.displayMinute(14 * 60, 0))
        assertEquals(12 * 60, TodayStats.displayMinute(16 * 60, 4))
    }

    @Test fun stepsByAddsElapsedShareOfCurrentHour() {
        val slots = IntArray(24).also { it[0] = 100; it[1] = 200; it[2] = 600 }
        assertEquals(300.0, TodayStats.stepsBy(slots, 120), 0.001)
        assertEquals(600.0, TodayStats.stepsBy(slots, 150), 0.001)
        assertEquals(900.0, TodayStats.stepsBy(slots, 24 * 60), 0.001)
    }

    @Test fun comparedToUsualAveragesSameWeekdayWithData() {
        val today = IntArray(24).also { it[9] = 2_000; it[10] = 500 }
        val usualDay = IntArray(24).also { it[9] = 1_000; it[10] = 1_200 }
        val history = mapOf(
            this.today.minusWeeks(1) to usualDay,
            this.today.minusWeeks(2) to usualDay,
            this.today.minusWeeks(3) to IntArray(24), // no hourly data: skipped
            this.today.minusDays(1) to IntArray(24) { 5_000 }, // wrong weekday: skipped
            this.today.minusWeeks(9) to IntArray(24) { 5_000 }, // too old: skipped
        )
        val usual = TodayStats.comparedToUsual(today, history, this.today, 10 * 60 + 30)!!
        assertEquals(2_500, usual.today)
        assertEquals(1_600, usual.usual)
        assertEquals(900, usual.delta)
        assertEquals(2, usual.days)
    }

    @Test fun comparedToUsualIsNullWithoutHistory() {
        assertNull(TodayStats.comparedToUsual(IntArray(24), emptyMap(), today, 600))
        assertNull(TodayStats.comparedToUsual(IntArray(24), mapOf(today.minusWeeks(1) to IntArray(24)), today, 600))
    }

    @Test fun averageTrendSkipsTodayAndMissingDays() {
        val totals = buildMap {
            put(today, 50_000) // today is never part of the averages
            for (d in 1..7) put(today.minusDays(d.toLong()), 10_000)
            for (d in 8..30) if (d % 2 == 0) put(today.minusDays(d.toLong()), 4_000)
        }
        val trend = TodayStats.averageTrend(totals, today)!!
        assertEquals(10_000, trend.avg7)
        // 7 days of 10,000 and 12 days of 4,000
        assertEquals(6_211, trend.avg30)
        assertEquals(61, trend.percent)
    }

    @Test fun averageTrendNeedsEnoughHistory() {
        val totals = (1..7).associate { today.minusDays(it.toLong()) to 8_000 }
        assertNull(TodayStats.averageTrend(totals, today))
        assertNull(TodayStats.averageTrend(emptyMap(), today))
    }

    @Test fun trendPercentHandlesZeroBase() {
        assertEquals(0, TodayStats.Trend(100, 0).percent)
        assertEquals(-50, TodayStats.Trend(500, 1_000).percent)
    }
}
