package com.nvllz.stepsy.fork.data

import com.nvllz.stepsy.util.Insight
import com.nvllz.stepsy.util.PeriodDelta
import com.nvllz.stepsy.util.RecordScope
import com.nvllz.stepsy.util.ReportPeriod
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TrendStatsTest {
    private val monday = LocalDate.of(2026, 3, 9)

    @Test fun weekdayAveragesSkipUnloggedDays() {
        val days = mapOf(
            monday to 4_000, monday.plusWeeks(1) to 6_000, // two Mondays
            monday.plusDays(2) to 0, // a logged Wednesday with no steps
            monday.plusDays(4) to -1, // not logged
        )
        assertArrayEquals(intArrayOf(5_000, -1, 0, -1, -1, -1, -1), TrendStats.weekdayAverages(days))
    }

    @Test fun rotatesWeekToTheFirstDay() {
        val mondayFirst = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        assertEquals(mondayFirst, TrendStats.fromFirstDay(mondayFirst, DayOfWeek.MONDAY))
        assertEquals(listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"), TrendStats.fromFirstDay(mondayFirst, DayOfWeek.SUNDAY))
        assertEquals("Sa", TrendStats.fromFirstDay(mondayFirst, DayOfWeek.SATURDAY).first())
    }

    @Test fun bestWeekdayNeedsTwoDays() {
        assertNull(TrendStats.bestWeekday(intArrayOf(5_000, -1, -1, -1, -1, -1, -1)))
        assertEquals(2, TrendStats.bestWeekday(intArrayOf(5_000, 1_000, 9_000, -1, -1, -1, -1)))
    }

    @Test fun hourProfileFindsPeakAndActiveHours() {
        val a = IntArray(24).also { it[8] = 300; it[9] = 249; it[18] = 1_000 }
        val b = IntArray(24).also { it[8] = 900; it[18] = 100 }
        val empty = IntArray(24)
        val p = TrendStats.hourProfile(listOf(a, b, empty))
        assertEquals(2, p.days)
        assertEquals(8, p.peakHour)
        assertEquals(1_200L, p.totals[8])
        assertEquals(3, p.activeHours) // 08 and 18 on day a, 08 on day b
        assertEquals(1.5f, p.activeHoursPerDay, 1e-6f)
    }

    @Test fun hourProfileWithoutDataIsEmpty() {
        val p = TrendStats.hourProfile(listOf(IntArray(24)))
        assertTrue(p.isEmpty)
        assertNull(p.peakHour)
        assertEquals(0f, p.activeHoursPerDay)
    }

    @Test fun goalHitRateRounds() {
        assertEquals(0, TrendStats.goalHitRate(0, 0))
        assertEquals(67, TrendStats.goalHitRate(2, 3))
        assertEquals(100, TrendStats.goalHitRate(7, 7))
    }

    @Test fun heatUsesGoalOrBestDay() {
        assertEquals(0.5f, TrendStats.heat(5_000, 10_000, 20_000))
        assertEquals(1f, TrendStats.heat(15_000, 10_000, 20_000))
        assertEquals(0.25f, TrendStats.heat(5_000, 0, 20_000))
        assertEquals(0f, TrendStats.heat(0, 10_000, 20_000))
    }

    @Test fun sharesSumToOne() {
        val s = TrendStats.shares(longArrayOf(1, 1, 2, 0))
        assertEquals(1f, s.sum(), 1e-6f)
        assertEquals(0.5f, s[2])
        assertArrayEquals(floatArrayOf(0f, 0f), TrendStats.shares(longArrayOf(0, 0)), 0f)
    }

    @Test fun splitsTheComparisonFromOtherInsights() {
        val prev = ReportPeriod.week(monday.minusWeeks(1))
        val delta = PeriodDelta(12, prev, paceBased = true)
        val split = TrendStats.splitInsights(listOf(Insight.VsPrevious(delta), Insight.BestWeek(RecordScope.EVER)))
        assertEquals(delta, split.delta)
        assertNull(split.same)
        assertEquals(listOf<Insight>(Insight.BestWeek(RecordScope.EVER)), split.rest)

        val same = Insight.SameAsPrevious(prev, false)
        assertEquals(same, TrendStats.splitInsights(listOf(same)).same)
    }
}
