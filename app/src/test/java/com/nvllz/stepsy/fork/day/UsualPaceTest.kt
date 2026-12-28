package com.nvllz.stepsy.fork.day

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Today against a usual day, with days that start and end at hours of their own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class UsualPaceTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 12)

    @Before fun setUp() { env = DayTestEnv() }
    @After fun tearDown() = env.close()

    private fun at(date: LocalDate, hour: Int) = DayRule.at(date, hour, zone)

    /** Writes down days with their bounds and hours; the hours count from midnight of the date. */
    private fun record(vararg days: Day) {
        val store = DayStore.get(env.ctx)
        store.replaceHours(days.flatMap { d -> d.hours.map { (h, n) -> at(d.date, 0) + h * 3_600_000L to n } }.toMap())
        store.replaceDays(days.sortedBy { it.date }.map { DayBounds(it.date, it.start, it.end) })
        WallLog.reset()
        DayClock.forgetOpenDay()
    }

    private class Day(val date: LocalDate, val start: Long, val end: Long?, val hours: Map<Int, Int>)

    private fun usualSaturday(weeksAgo: Long) = sat.minusWeeks(weeksAgo).let {
        // Up at 08:00, 500 an hour until 20:00.
        Day(it, at(it, 8), at(it.plusDays(1), 8), (8..19).associateWith { 500 })
    }

    @Test fun aLateStartIsBehindByWhatAUsualDayAlreadyWalked() {
        record(usualSaturday(1), usualSaturday(2), Day(sat, at(sat, 11), null, mapOf(11 to 400, 12 to 100)))
        val pace = UsualPace.load(env.ctx, sat, at(sat, 13))!!
        val usual = pace.compared()!!
        assertEquals(500, usual.today)
        assertEquals(2_500, usual.usual) // 08:00 to 13:00, the hours before today's start included
        // A usual day has 3,500 left at 13:00, so 5,000 more is out of reach and 2,000 takes four hours.
        assertNull(pace.goalEta(500, 5_500, at(sat, 13)))
        assertEquals(at(sat, 17), pace.goalEta(500, 2_500, at(sat, 13)))
    }

    @Test fun anEarlyStartComparesTheSameHours() {
        record(usualSaturday(1), Day(sat, at(sat, 5), null, mapOf(5 to 900, 9 to 500)))
        val usual = UsualPace.load(env.ctx, sat, at(sat, 10))!!.compared()!!
        assertEquals(1_400, usual.today)
        assertEquals(1_000, usual.usual)
    }

    @Test fun aNightOutCountsForTheDayItBelongsTo() {
        // Last Saturday ran until 12:00 on Sunday: dancing until 05:00, and a walk home at 05:00.
        val before = sat.minusWeeks(1)
        val hours = mapOf(14 to 1_000, 23 to 2_000, 26 to 3_000, 29 to 700)
        record(Day(before, at(before, 13), at(before.plusDays(1), 12), hours), Day(sat, at(sat, 13), null, mapOf(14 to 1_000, 23 to 1_500)))
        val midnight = UsualPace.load(env.ctx, sat, at(sat.plusDays(1), 0))!!.compared()!!
        assertEquals(2_500, midnight.today)
        assertEquals(3_000, midnight.usual)
        // Still out at 04:30 and later: the day goes on past the next 04:00, and so does the usual one.
        val late = UsualPace.load(env.ctx, sat, at(sat.plusDays(1), 6))!!
        assertEquals(2_500, late.compared()!!.today)
        assertEquals(6_700, late.compared()!!.usual)
        val two = UsualPace.load(env.ctx, sat, at(sat.plusDays(1), 2))!!
        assertEquals(at(sat.plusDays(1), 5) + 20 * 60_000L, two.goalEta(2_500, 5_700, at(sat.plusDays(1), 2)))
    }

    @Test fun theFixedDayStartIsTheLineThen() {
        env.close()
        env = DayTestEnv(dayStartHour = 2)
        DayClock.setDynamicSetting(env.ctx, false)
        record(usualSaturday(1), Day(sat, at(sat, 2), null, mapOf(9 to 300)))
        val pace = UsualPace.load(env.ctx, sat, at(sat, 10))!!
        assertEquals(at(sat, 2), pace.anchorMs)
        assertEquals(1_000, pace.compared()!!.usual)
        assertEquals(300, pace.compared()!!.today)
    }

    @Test fun nothingToCompareWithoutThatWeekday() {
        record(Day(sat, at(sat, 8), null, mapOf(9 to 300)))
        assertNull(UsualPace.load(env.ctx, sat, at(sat, 10))!!.compared())
    }
}
