package com.nvllz.stepsy.fork.day

import com.nvllz.stepsy.util.Util
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Placing upstream's slots on the wall clock, and re-splitting totals over new days. */
class DayRewriteTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val day = LocalDate.of(2026, 12, 10)

    private fun wall(label: LocalDate, hour: Int, dayStart: Int) = DayRewrite.wallHourOf(label, hour, dayStart, zone)

    @Test fun bootstrapWithMidnightStart() {
        for (h in 0..23) assertEquals(DayRule.at(day, h, zone), wall(day, h, 0))
    }

    @Test fun bootstrapWithDayStartingAt4() {
        // Day L runs L 04:00 to L+1 04:00: hours 0-3 under L are the next morning.
        assertEquals(DayRule.at(day.plusDays(1), 0, zone), wall(day, 0, 4))
        assertEquals(DayRule.at(day.plusDays(1), 3, zone), wall(day, 3, 4))
        assertEquals(DayRule.at(day, 4, zone), wall(day, 4, 4))
        assertEquals(DayRule.at(day, 23, zone), wall(day, 23, 4))
    }

    @Test fun bootstrapWithDayStartingAt22() {
        // Day L runs L-1 22:00 to L 22:00: hours 22 and 23 under L are the evening before.
        assertEquals(DayRule.at(day.minusDays(1), 22, zone), wall(day, 22, 22))
        assertEquals(DayRule.at(day.minusDays(1), 23, zone), wall(day, 23, 22))
        assertEquals(DayRule.at(day, 0, zone), wall(day, 0, 22))
        assertEquals(DayRule.at(day, 21, zone), wall(day, 21, 22))
    }

    @Test fun bootstrapPutsEveryHourBackUnderItsLabel() {
        for (start in listOf(0, 4, 22)) for (h in 0..23) {
            assertEquals("start $start hour $h", day.toString(), Util.labelWith(start, wall(day, h, start), zone))
        }
    }

    @Test fun bootstrapSumsSlots() {
        val hours = DayRewrite.bootstrap(
            listOf(Triple("2026-12-10", 23, 500), Triple("2026-12-10", 0, 300), Triple("2026-12-10", 1, 0)),
            dayStartHour = 4, zone = zone,
        )
        assertEquals(mapOf(DayRule.at(day, 23, zone) to 500, DayRule.at(day.plusDays(1), 0, zone) to 300), hours)
    }

    @Test fun rewriteMovesOnlyHourlyStepsAndKeepsTheRest() {
        val fri = day
        val sat = day.plusDays(1)
        // Fixed midnight days: Friday 07-22 and Saturday's 00-02 after midnight, Saturday 10-12.
        val hours = HashMap<Long, Int>()
        for (h in 7..23) hours[DayRule.at(fri, h, zone)] = 500
        for (h in 0..2) hours[DayRule.at(sat, h, zone)] = 800
        for (h in 10..12) hours[DayRule.at(sat, h, zone)] = 400
        val oldSlots = hours.map { (ms, steps) -> Triple(DayRule.dateOf(ms, zone).toString(), DayRule.hourOfDay(ms, zone), steps) }
        // Friday has 1000 steps without hourly data (a manual edit); Thursday predates hourly tracking.
        val oldTotals = mapOf(
            "2026-12-09" to 7000,
            "2026-12-10" to 17 * 500 + 1000,
            "2026-12-11" to 3 * 800 + 3 * 400,
        )
        val days = DayRule.walk(fri, DayRule.at(fri, 7, zone), DayRule.at(sat, 20, zone), zone) { hours[it] ?: 0 }
        assertEquals(listOf(fri, sat), days.map { it.label })
        assertEquals(DayRule.at(sat, 10, zone), days[1].startMs)

        val result = DayRewrite.rewrite(oldTotals, oldSlots, hours, days, zone)
        val totals = result.totals.toMap()
        assertEquals(7000, totals["2026-12-09"])
        assertEquals(17 * 500 + 1000 + 3 * 800, totals["2026-12-10"])
        assertEquals(3 * 400, totals["2026-12-11"])
        assertEquals(oldTotals.values.sum(), totals.values.sum())
        assertEquals(listOf(0, 1, 2), result.slots.filter { it.first == "2026-12-10" && it.second < 3 }.map { it.second })
        assertEquals(listOf(10, 11, 12), result.slots.filter { it.first == "2026-12-11" }.map { it.second })
    }

    @Test fun dayLongerThan24HoursFoldsSameHourTogether() {
        val sat = day
        val sun = day.plusDays(1)
        val hours = mapOf(DayRule.at(sat, 8, zone) to 300, DayRule.at(sun, 8, zone) to 200)
        val days = listOf(DayBounds(sat, DayRule.at(sat, 7, zone), DayRule.at(sun, 13, zone)), DayBounds(sun, DayRule.at(sun, 13, zone), null))
        val folded = DayRewrite.fold(hours, days, zone)
        assertEquals(500, folded.getValue(sat)[8])
    }
}
