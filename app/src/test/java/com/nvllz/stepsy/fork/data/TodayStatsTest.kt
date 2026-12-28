package com.nvllz.stepsy.fork.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TodayStatsTest {
    private val today = LocalDate.of(2026, 12, 12) // a Saturday

    private fun days(vararg steps: Int): Map<LocalDate, Int> =
        steps.withIndex().associate { (i, s) -> today.minusDays(i.toLong()) to s }

    private fun streak(totals: Map<LocalDate, Int>, goal: Int = 8_000) = TodayStats.goalStreak(totals, today, Goals.of(goal))

    @Test fun streakCountsTodayOnlyOnceMet() {
        assertEquals(3, streak(days(8_000, 9_000, 8_500, 4_000)))
        assertEquals(2, streak(days(3_000, 9_000, 8_500, 4_000)))
    }

    @Test fun streakStopsAtMissingDay() {
        assertEquals(1, streak(mapOf(today.minusDays(1) to 9_000, today.minusDays(3) to 9_000)))
    }

    @Test fun streakIsZeroWithoutGoalOrHistory() {
        assertEquals(0, streak(days(9_000, 9_000), goal = 0))
        assertEquals(0, streak(emptyMap()))
        assertEquals(0, streak(days(100, 7_999)))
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

    @Test fun alignPutsHoursOnTheClockOfTheMorning() {
        val four = 1_000L * 3_600_000 // any whole hour stands in for 04:00
        fun hour(h: Int) = four + h * 3_600_000L
        val slots = TodayStats.align(mapOf(hour(-1) to 5, hour(0) to 10, hour(6) to 600, hour(27) to 80, hour(50) to 1), four)
        assertEquals(TodayStats.ALIGNED_HOURS, slots.size)
        assertEquals(15, slots[0]) // what came before counts from the start
        assertEquals(600, slots[6])
        assertEquals(80, slots[27]) // 07:00 after a night out
        assertEquals(1, slots[35])
    }

    @Test fun usualCurveRunsThroughTheMiddleOfTheDays() {
        val days = listOf(100, 200, 300, 400).map { n -> IntArray(36).also { it[2] = n } }
        val curve = TodayStats.usualCurve(days, fromMinute = 60, hours = 3)!!
        assertArrayEquals(floatArrayOf(0f, 0f, 250f, 250f), curve.average, 0.01f)
        assertEquals(175f, curve.low[3], 0.01f)
        assertEquals(325f, curve.high[3], 0.01f)
        assertNull(TodayStats.usualCurve(emptyList(), 0, 24))
        // One day is enough for a line, with no width around it.
        val one = TodayStats.usualCurve(days.take(1), 0, 4)!!
        assertEquals(one.low[4], one.high[4], 0f)
    }
}
