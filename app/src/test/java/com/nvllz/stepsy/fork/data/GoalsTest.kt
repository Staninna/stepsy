package com.nvllz.stepsy.fork.data

import com.nvllz.stepsy.util.DaySeries
import com.nvllz.stepsy.util.ReportCompute
import com.nvllz.stepsy.util.ReportKind
import com.nvllz.stepsy.util.ReportPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** The goal each day had, and everything that counts goal days with it. */
class GoalsTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private val thu = mon.plusDays(3)

    /** 8,000 until Wednesday, 10,000 from Thursday on. */
    private val raised = Goals.of(8_000).change(10_000, thu, tracked = true)

    @Test fun aChangeCountsFromItsDayOn() {
        assertEquals(8_000, raised.on(mon))
        assertEquals(8_000, raised.on(thu.minusDays(1)))
        assertEquals(10_000, raised.on(thu))
        assertEquals(10_000, raised.on(thu.plusYears(1)))
        assertEquals(10_000, raised.current)
        assertTrue(raised.met(mon, 8_000))
        assertFalse(raised.met(thu, 9_999))
    }

    @Test fun theSameGoalChangesNothing() {
        assertEquals(raised, raised.change(10_000, thu.plusDays(5), tracked = true))
    }

    @Test fun onlyTheLastGoalOfADayStays() {
        val tried = raised.change(12_000, thu, tracked = true).change(9_000, thu, tracked = true)
        assertEquals(9_000, tried.on(thu))
        assertEquals(8_000, tried.on(mon))
        // Back to the goal of the day before: as if nothing happened.
        assertEquals(Goals.of(8_000), tried.change(8_000, thu, tracked = true))
    }

    @Test fun aNewUserHasNoOldGoal() {
        assertEquals(Goals.of(6_000), Goals.of(10_000).change(6_000, mon, tracked = false))
    }

    @Test fun aGoalTurnedOffIsNeverMet() {
        val off = raised.change(0, thu.plusDays(1), tracked = true)
        assertFalse(off.met(thu.plusDays(1), 50_000))
        assertTrue(off.met(thu, 10_000))
    }

    @Test fun anImportBringsItsGoalForAllDaysUnlessThisPhoneKnowsBetter() {
        assertEquals(Goals.of(7_000), Goals.of(10_000).afterImport(7_000, thu))
        val known = raised.afterImport(7_000, thu.plusDays(2))
        assertEquals(8_000, known.on(mon))
        assertEquals(10_000, known.on(thu))
        assertEquals(7_000, known.on(thu.plusDays(2)))
    }

    private val week = mapOf(
        mon to 8_100, mon.plusDays(1) to 8_200, mon.plusDays(2) to 9_000, thu to 10_100, thu.plusDays(1) to 9_500,
    )

    @Test fun theStreakMeasuresEachDayByItsOwnGoal() {
        assertEquals(4, TodayStats.goalStreak(week - thu.plusDays(1), thu, raised))
        assertEquals(4, TodayStats.goalStreak(week, thu.plusDays(1), raised))
        assertEquals(Streak(4, mon, thu), RecordStats.currentStreak(week, raised, thu.plusDays(1)))
    }

    @Test fun recordsKeepTheirGoalDays() {
        val r = RecordStats.compute(week.toList(), emptyList(), raised, DayOfWeek.MONDAY, thu.plusDays(1))!!
        assertEquals(4, r.goalDays)
        assertEquals(Streak(4, mon, thu), r.longestStreak)
    }

    @Test fun reportsKeepTheirGoalDays() {
        val series = DaySeries(mon, IntArray(5) { week.getValue(mon.plusDays(it.toLong())) })
        val period = ReportPeriod(ReportKind.WEEK, mon, mon.plusDays(6))
        val today = thu.plusDays(1)
        val report = ReportCompute.build(series, period, today, raised.current, DayOfWeek.MONDAY, raised)
        assertEquals(4, report.goalDays)
        assertEquals(4, report.longestGoalRun)
        // Without a history every day is measured by the goal of now, as before.
        assertEquals(1, ReportCompute.build(series, period, today, 10_000, DayOfWeek.MONDAY).goalDays)
    }
}
