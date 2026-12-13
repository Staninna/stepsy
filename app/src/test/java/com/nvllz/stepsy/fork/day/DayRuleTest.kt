package com.nvllz.stepsy.fork.day

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The sleep rule on hand-made wall-clock hour series. */
class DayRuleTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = sat.plusDays(1)
    private val mon = sat.plusDays(2)
    private val tue = sat.plusDays(3)

    /** Builds an hourly series; [active] adds [steps] to every hour from [from] up to (not including) [to]. */
    private class Series(val zone: ZoneId) {
        val hours = HashMap<Long, Int>()
        fun active(date: LocalDate, from: Int, to: Int, steps: Int = 600): Series {
            var ms = DayRule.at(date, from, zone)
            val end = DayRule.at(date.plusDays((to / 24).toLong()), to % 24, zone)
            while (ms < end) {
                hours[ms] = (hours[ms] ?: 0) + steps
                ms += 3_600_000L
            }
            return this
        }
        fun at(date: LocalDate, hour: Int, steps: Int) = active(date, hour, hour + 1, steps)
        val steps: (Long) -> Int get() = { hours[it] ?: 0 }
    }

    private fun next(series: Series, label: LocalDate, startHour: Int, now: Long = DayRule.at(tue, 12, zone)) =
        DayRule.nextStart(label, DayRule.at(label, startHour, zone), now, zone, series.steps)?.ms

    @Test fun nightOutBelongsToTheEveningBefore() {
        // Wake 07:00 Sat, out 22:00-06:00, asleep 06:00-13:00, up at 13:00 Sun.
        val s = Series(zone).active(sat, 7, 22).active(sat, 22, 30, 900).active(sun, 13, 22)
        assertEquals(DayRule.at(sun, 13, zone), next(s, sat, 7))
    }

    @Test fun normalNight() {
        val s = Series(zone).active(sat, 7, 23).active(sun, 7, 22)
        assertEquals(DayRule.at(sun, 7, zone), next(s, sat, 7))
    }

    @Test fun quietEveningBeforeGoingOutDoesNotEndTheDay() {
        // Couch 19:00-22:00 (three quiet hours), out 22:00-03:00, asleep until 10:00.
        val s = Series(zone).active(sat, 7, 19).at(sat, 19, 30).at(sat, 20, 10).at(sat, 21, 50)
            .active(sat, 22, 27).active(sun, 10, 20)
        assertEquals(DayRule.at(sun, 10, zone), next(s, sat, 7))
    }

    @Test fun bathroomTripStaysQuiet() {
        val s = Series(zone).active(sat, 7, 23).at(sun, 3, 40).active(sun, 7, 22)
        assertEquals(DayRule.at(sun, 7, zone), next(s, sat, 7))
    }

    @Test fun allNighterFallsBackAt16() {
        val s = Series(zone).active(sat, 7, 44)
        assertNull(next(s, sat, 7, now = DayRule.at(sun, 15, zone) + 59 * 60_000L))
        assertEquals(DayRule.at(sun, 16, zone), next(s, sat, 7, now = DayRule.at(sun, 16, zone)))
    }

    @Test fun earlySleeper() {
        val s = Series(zone).active(sat, 6, 21).active(sun, 5, 21)
        assertEquals(DayRule.at(sun, 5, zone), next(s, sat, 6))
    }

    @Test fun napAfterAnAllNighterDoesNotEndTheNextDay() {
        // Up all Saturday night, nap 15:00-18:00 Sunday, evening, asleep 23:00, up 07:00 Monday.
        val s = Series(zone).active(sat, 7, 39).active(sun, 18, 23).active(mon, 7, 20)
        val days = DayRule.walk(sat, DayRule.at(sat, 7, zone), DayRule.at(mon, 12, zone), zone, steps = s.steps)
        assertEquals(
            listOf(
                DayBounds(sat, DayRule.at(sat, 7, zone), DayRule.at(sun, 16, zone)),
                DayBounds(sun, DayRule.at(sun, 16, zone), DayRule.at(mon, 7, zone), DaySignal.CUTOFF),
                DayBounds(mon, DayRule.at(mon, 7, zone), null, DaySignal.STEPS),
            ),
            days,
        )
    }

    @Test fun phoneDeadForTwoDaysNeverKeepsADayOpenPastTheFallback() {
        val s = Series(zone).active(sat, 7, 22).active(tue, 9, 18)
        val days = DayRule.walk(sat, DayRule.at(sat, 7, zone), DayRule.at(tue, 10, zone), zone, steps = s.steps)
        assertEquals(listOf(sat, sun, mon, tue), days.map { it.label })
        assertEquals(DayRule.at(sun, 16, zone), days[0].endMs)
        assertEquals(DayRule.at(mon, 16, zone), days[1].endMs)
        assertEquals(DayRule.at(tue, 9, zone), days[2].endMs)
        assertNull(days[3].endMs)
        // Still dead on Monday morning: Sunday is open, Saturday closed at 16:00.
        val monday = DayRule.walk(sat, DayRule.at(sat, 7, zone), DayRule.at(mon, 9, zone), zone, steps = s.steps)
        assertEquals(listOf(sat, sun), monday.map { it.label })
    }

    @Test fun springForwardCountsRealHours() {
        // 2026-03-29 02:00 does not exist in Amsterdam. Quiet 00:00, 01:00, 03:00 is three real hours.
        val fri = LocalDate.of(2026, 3, 28)
        val sunday = fri.plusDays(1)
        val s = Series(zone).active(fri, 7, 24).active(sunday, 4, 20)
        assertEquals(DayRule.at(sunday, 4, zone), next(s, fri, 7, now = DayRule.at(sunday, 12, zone)))
        // Quiet 01:00 and 03:00 only: two real hours, no sleep; the day falls back at 16:00.
        val short = Series(zone).active(fri, 7, 25).active(sunday, 4, 20)
        assertEquals(DayRule.at(sunday, 16, zone), next(short, fri, 7, now = DayRule.at(sunday, 17, zone)))
    }

    @Test fun fallBackCountsTheRepeatedHour() {
        // 2026-10-25 02:00-03:00 happens twice. Quiet 02:00, 02:00, 03:00, 04:00, up at 05:00.
        val sat2 = LocalDate.of(2026, 10, 24)
        val sun2 = sat2.plusDays(1)
        val s = Series(zone).active(sat2, 7, 26).active(sun2, 5, 20)
        val start = DayRule.at(sat2, 7, zone)
        val wake = DayRule.nextStart(sat2, start, DayRule.at(sun2, 12, zone), zone, s.steps)?.ms
        assertEquals(DayRule.at(sun2, 5, zone), wake)
        // 22 wall-clock hours from 07:00 to 05:00 the next morning, 23 real ones.
        assertEquals(23L * 3_600_000L, wake!! - start)
    }

    @Test fun userWhoNeverWalksAtNight() {
        val s = Series(zone).active(sat, 8, 18, 300).active(sun, 8, 18, 300)
        assertEquals(DayRule.at(sun, 8, zone), next(s, sat, 8))
        // A slow day: 60 steps an hour around the clock, short walks at 09, 13 and 17.
        val slow = Series(zone).active(sat, 0, 48, 60).at(sat, 9, 90).at(sat, 13, 90).at(sat, 17, 90).at(sun, 9, 90)
        assertEquals(DayRule.at(sun, 9, zone), next(slow, sat, 9))
    }

    @Test fun runningHourWakesAtOneHundredSteps() {
        val s = Series(zone).active(sat, 7, 23).at(sun, 7, 99)
        val during = DayRule.at(sun, 7, zone) + 20 * 60_000L
        assertNull(next(s, sat, 7, now = during))
        s.at(sun, 7, 1)
        assertEquals(DayRule.at(sun, 7, zone), next(s, sat, 7, now = during))
    }

    @Test fun fixedDaysMatchUpstreamLabels() {
        for (hour in listOf(22, 0, 4)) {
            val days = DayRule.fixedDays(hour, DayRule.at(sat, 12, zone), DayRule.at(tue, 12, zone), zone)
            for (day in days) {
                assertEquals(day.label, DayRule.fixedLabel(hour, day.startMs, zone))
                day.endMs?.let { assertEquals(day.label, DayRule.fixedLabel(hour, it - 1, zone)) }
            }
        }
    }
}
