package com.nvllz.stepsy.fork.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MoreStatsTest {
    private val mon = LocalDate.of(2026, 12, 7)

    @Test fun medianOfOddAndEvenCounts() {
        assertEquals(500, TrendStats.median(mapOf(mon to 100, mon.plusDays(1) to 500, mon.plusDays(2) to 9_000)))
        assertEquals(300, TrendStats.median(mapOf(mon to 100, mon.plusDays(1) to 500)))
        assertNull(TrendStats.median(mapOf(mon to -1)))
    }

    @Test fun weekSplitNeedsBothKinds() {
        val days = mapOf(mon to 8_000, mon.plusDays(1) to 6_000, mon.plusDays(5) to 3_000, mon.plusDays(6) to 5_000)
        assertEquals(WeekSplit(7_000, 4_000), TrendStats.weekSplit(days))
        assertNull(TrendStats.weekSplit(mapOf(mon to 8_000)))
    }

    @Test fun projectionUsesCompleteDaysAndTodayAtLeastAverage() {
        val today = mon.plusDays(2)
        val days = mapOf(mon to 6_000, mon.plusDays(1) to 4_000, today to 1_000)
        // 10,000 past + today counted as 5,000 + 4 days left at 5,000.
        assertEquals(35_000L, TrendStats.projection(days, mon, mon.plusDays(6), today))
        assertEquals(37_000L, TrendStats.projection(days + (today to 7_000), mon, mon.plusDays(6), today))
        assertNull(TrendStats.projection(mapOf(mon to 100), mon, mon.plusDays(6), mon))
        assertNull(TrendStats.projection(days, mon, mon.plusDays(6), mon.plusDays(9)))
    }

    @Test fun dayStartsAverageAndSpread() {
        assertEquals(DayStarts(450, 360, 540, 3), TrendStats.dayStarts(listOf(450, 360, 540)))
        assertNull(TrendStats.dayStarts(emptyList()))
    }

    @Test fun goalEtaFollowsUsualDay() {
        // A usual day walks 1,000 steps in each hour from 08:00 to 17:59.
        val usual = IntArray(24) { if (it in 8..17) 1_000 else 0 }
        // At 12:00 with 3,000 steps and a 6,000 goal, a usual afternoon gets there at 15:00.
        assertEquals(15 * 60, TodayStats.goalEta(3_000, listOf(usual), 12 * 60, 6_000))
        assertNull(TodayStats.goalEta(3_000, listOf(usual), 12 * 60, 20_000))
        assertNull(TodayStats.goalEta(6_000, listOf(usual), 12 * 60, 6_000))
        assertNull(TodayStats.goalEta(3_000, emptyList(), 12 * 60, 6_000))
    }

    @Test fun bestBeforeIgnoresToday() {
        assertEquals(9_000, TodayStats.bestBefore(mapOf(mon to 9_000, mon.plusDays(1) to 12_000), mon.plusDays(1)))
        assertNull(TodayStats.bestBefore(mapOf(mon to 9_000), mon))
    }

    @Test fun yearToDateComparesSameDate() {
        val today = LocalDate.of(2026, 3, 1)
        val days = mapOf(
            LocalDate.of(2025, 1, 10) to 5_000,
            LocalDate.of(2025, 3, 1) to 5_000,
            LocalDate.of(2025, 3, 2) to 9_999,
            LocalDate.of(2026, 2, 1) to 15_000,
        )
        val ytd = RecordStats.yearToDate(days, today)!!
        assertEquals(15_000L, ytd.thisYear)
        assertEquals(10_000L, ytd.lastYear)
        assertEquals(50, ytd.percent)
        assertNull(RecordStats.yearToDate(mapOf(today to 1), today))
    }

    @Test fun yearToDateOnLeapDayUsesFebruary28() {
        assertEquals(LocalDate.of(2027, 2, 28), RecordStats.yearToDate(mapOf(LocalDate.of(2027, 1, 1) to 1), LocalDate.of(2028, 2, 29))!!.lastEnd)
    }

    @Test fun journeyCountsDoneRoutes() {
        assertEquals(Journey(0, RecordStats.JOURNEYS[0]), RecordStats.journey(10.0))
        assertEquals(Journey(2, RecordStats.JOURNEYS[2]), RecordStats.journey(800.0))
        assertEquals(Journey(RecordStats.JOURNEYS.size, null), RecordStats.journey(500_000.0))
    }
}
