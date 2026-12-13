package com.nvllz.stepsy.fork.day

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The sleep rule with screen use, on hand-made hourly steps and screen events. */
class ScreenRuleTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = sat.plusDays(1)
    private val mon = sat.plusDays(2)
    private val tue = sat.plusDays(3)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0, second: Int = 0) =
        DayRule.at(date, hour, zone) + minute * 60_000L + second * 1_000L

    private inner class Steps {
        val hours = HashMap<Long, Int>()
        fun active(date: LocalDate, from: Int, to: Int, steps: Int = 600): Steps {
            var ms = DayRule.at(date, from, zone)
            val end = DayRule.at(date.plusDays((to / 24).toLong()), to % 24, zone)
            while (ms < end) {
                hours[ms] = (hours[ms] ?: 0) + steps
                ms += 3_600_000L
            }
            return this
        }
        fun at(date: LocalDate, hour: Int, steps: Int) = active(date, hour, hour + 1, steps)
        val fn: (Long) -> Int get() = { hours[it] ?: 0 }
    }

    private class Screen {
        val events = ArrayList<ScreenEvent>()
        fun start(ms: Long, on: Boolean = false) = apply {
            events.add(ScreenEvent(ms, ScreenTimeline.START))
            events.add(ScreenEvent(ms, if (on) ScreenTimeline.ON else ScreenTimeline.OFF))
        }
        fun stop(ms: Long) = apply { events.add(ScreenEvent(ms, ScreenTimeline.STOP)) }
        fun on(ms: Long) = apply { events.add(ScreenEvent(ms, ScreenTimeline.ON)) }
        fun off(ms: Long) = apply { events.add(ScreenEvent(ms, ScreenTimeline.OFF)) }
        /** Screen on at [ms] for [minutes], unlocked right away. */
        fun session(ms: Long, minutes: Int) = apply {
            on(ms)
            events.add(ScreenEvent(ms + 2_000L, ScreenTimeline.UNLOCK))
            off(ms + minutes * 60_000L)
        }
        fun timeline(live: Boolean = true) = ScreenTimeline.of(events.sortedBy { it.ms }, live)
    }

    /** A Saturday up at 07:00, walking until 23:00, phone in use in the evening, screen off at 23:30. */
    private fun evening(steps: Steps = Steps()): Pair<Steps, Screen> {
        steps.active(sat, 7, 23)
        val screen = Screen().start(at(sat, 8)).session(at(sat, 12), 15).session(at(sat, 21), 40).session(at(sat, 23), 30)
        return steps to screen
    }

    private fun next(steps: Steps, screen: ScreenTimeline?, now: Long = at(tue, 12), label: LocalDate = sat, startHour: Int = 7) =
        DayRule.nextStart(label, DayRule.at(label, startHour, zone), now, zone, steps.fn, screen)

    @Test fun screenOffAndQuietIsASleep() {
        val (steps, screen) = evening()
        steps.active(sun, 9, 22)
        screen.session(at(sun, 7, 10), 25)
        assertEquals(DayStart(at(sun, 7), DaySignal.SCREEN), next(steps, screen.timeline()))
        // The step rule alone waits for the first busy hour.
        assertEquals(DayStart(at(sun, 9), DaySignal.STEPS), next(steps, null))
    }

    @Test fun nightOutWithThePhoneInAPocketIsNoSleep() {
        // Screen off from 22:00, out walking until 06:00, asleep until 13:00.
        val steps = Steps().active(sat, 7, 22).active(sat, 22, 30, 900).active(sun, 13, 22)
        val screen = Screen().start(at(sat, 8)).session(at(sat, 21), 30).session(at(sun, 13, 5), 30)
        assertEquals(DayStart(at(sun, 13), DaySignal.STEPS), next(steps, screen.timeline()))
    }

    @Test fun briefCheckAtSixDoesNotWake() {
        val (steps, screen) = evening()
        steps.active(sun, 11, 22)
        // A look at the clock, in two bursts 40 seconds apart: one session of 3 minutes.
        screen.session(at(sun, 6), 1).session(at(sun, 6, 1, 40), 2)
        screen.session(at(sun, 10), 30)
        assertEquals(DayStart(at(sun, 10), DaySignal.SCREEN), next(steps, screen.timeline()))
    }

    @Test fun realSessionAtSixWakes() {
        val (steps, screen) = evening()
        steps.active(sun, 11, 22)
        screen.session(at(sun, 6), 20).session(at(sun, 10), 30)
        assertEquals(DayStart(at(sun, 6), DaySignal.SCREEN), next(steps, screen.timeline()))
    }

    @Test fun phoneOnTheDeskAllMorningButUnlockedAtTen_past_nine() {
        // The motivating morning: no hour reaches 100 steps before 16:00.
        val (steps, screen) = evening()
        steps.active(sun, 9, 16, 60).active(sun, 16, 22)
        screen.session(at(sun, 9, 10), 30)
        assertEquals(DayStart(at(sun, 16), DaySignal.CUTOFF), next(steps, null))
        assertEquals(DayStart(at(sun, 9), DaySignal.SCREEN), next(steps, screen.timeline()))
    }

    @Test fun runningSessionWakesOnceItLastsLongEnough() {
        val (steps, screen) = evening()
        screen.on(at(sun, 9, 10))
        val timeline = screen.timeline(live = true)
        assertNull(next(steps, timeline, now = at(sun, 9, 12)))
        assertEquals(at(sun, 9, 15), timeline.pendingRealAt(at(sun, 9, 12)))
        assertNull(next(steps, timeline, now = at(sun, 9, 14, 59)))
        assertEquals(DayStart(at(sun, 9), DaySignal.SCREEN), next(steps, timeline, now = at(sun, 9, 15)))
        assertNull(timeline.pendingRealAt(at(sun, 9, 16)))
    }

    @Test fun earlierOfScreenAndSteps() {
        val (stepsFirst, screenLate) = evening()
        stepsFirst.active(sun, 7, 22)
        screenLate.session(at(sun, 8, 20), 30)
        assertEquals(DayStart(at(sun, 7), DaySignal.STEPS), next(stepsFirst, screenLate.timeline()))

        val (stepsLate, screenFirst) = evening()
        stepsLate.active(sun, 9, 22)
        screenFirst.session(at(sun, 6, 30), 30)
        assertEquals(DayStart(at(sun, 6), DaySignal.SCREEN), next(stepsLate, screenFirst.timeline()))
    }

    @Test fun sessionBeforeFourDoesNotCancelTheSleep() {
        // Asleep 23:30, half an hour on the phone at 03:00, asleep again, up and walking at 05:00.
        val (steps, screen) = evening()
        steps.active(sun, 5, 22)
        screen.session(at(sun, 3), 30).session(at(sun, 5, 40), 20)
        assertEquals(DayStart(at(sun, 5), DaySignal.STEPS), next(steps, screen.timeline()))
    }

    @Test fun evenTheScreenFallsBackAtSixteen() {
        // On the phone all night: no three hours with the screen off.
        val (steps, screen) = evening()
        for (h in 0 until 16) screen.session(at(sun, h), 50)
        assertNull(next(steps, screen.timeline(), now = at(sun, 15, 59)))
        assertEquals(DayStart(at(sun, 16), DaySignal.CUTOFF), next(steps, screen.timeline(), now = at(sun, 16)))
    }

    @Test fun serviceKilledDuringTheNightFallsBackToSteps() {
        val (steps, screen) = evening()
        steps.active(sun, 9, 16, 60).active(sun, 16, 22)
        // Killed some time after 23:30 (the last event), started again at 09:30.
        screen.start(at(sun, 9, 30)).session(at(sun, 9, 40), 30)
        assertEquals(DayStart(at(sun, 16), DaySignal.CUTOFF), next(steps, screen.timeline()))

        // A clean stop and start a few seconds apart keeps the night covered.
        val (steps2, screen2) = evening()
        steps2.active(sun, 9, 16, 60).active(sun, 16, 22)
        screen2.stop(at(sun, 2)).start(at(sun, 2, 0, 20)).session(at(sun, 9, 10), 30)
        assertEquals(DayStart(at(sun, 9), DaySignal.SCREEN), next(steps2, screen2.timeline()))
    }

    @Test fun recordingThatStartedAfterBedtimeFallsBackToSteps() {
        // Installed at 01:00: the evening isn't covered.
        val steps = Steps().active(sat, 7, 23).active(sun, 9, 16, 60).active(sun, 16, 22)
        val screen = Screen().start(at(sun, 1)).session(at(sun, 9, 10), 30)
        assertEquals(next(steps, null), next(steps, screen.timeline()))
        // A recorder that is not running any more covers only up to its last event.
        val stopped = Screen().start(at(sat, 8)).session(at(sat, 23), 30).session(at(sun, 9, 10), 30)
        assertEquals(DayStart(at(sun, 9), DaySignal.SCREEN), next(steps, stopped.timeline(live = false)))
        assertEquals(DayStart(at(sun, 16), DaySignal.CUTOFF), next(steps, Screen().start(at(sat, 8)).session(at(sat, 23), 30).timeline(live = false)))
    }

    @Test fun springForwardCountsRealHoursOfSleep() {
        // 2026-03-29 02:00 does not exist in Amsterdam.
        val fri = LocalDate.of(2026, 3, 28)
        val sunday = fri.plusDays(1)
        val steps = Steps().active(fri, 7, 24).active(sunday, 9, 20)
        // Screen off 00:30 to 04:20: three wall-clock hours fifty, two real hours fifty. Not a sleep.
        val screen = Screen().start(at(fri, 8)).session(at(sunday, 0), 30).session(at(sunday, 4, 20), 20)
        assertEquals(DayStart(at(sunday, 9), DaySignal.STEPS), next(steps, screen.timeline(), now = at(sunday, 12), label = fri))
        // Off from 00:30 to 05:10: three real hours forty. Wakes at 05:00.
        val longer = Screen().start(at(fri, 8)).session(at(sunday, 0), 30).session(at(sunday, 5, 10), 20)
        assertEquals(DayStart(at(sunday, 5), DaySignal.SCREEN), next(steps, longer.timeline(), now = at(sunday, 12), label = fri))
    }

    @Test fun fallBackNightGetsTheRepeatedHour() {
        // 2026-10-25 02:00-03:00 happens twice: off 01:30 to 04:10 is three real hours forty.
        val sat2 = LocalDate.of(2026, 10, 24)
        val sun2 = sat2.plusDays(1)
        val steps = Steps().active(sat2, 7, 25).active(sun2, 9, 20)
        val screen = Screen().start(at(sat2, 8)).session(at(sun2, 1), 30).session(at(sun2, 4, 10), 20)
        val wake = next(steps, screen.timeline(), now = at(sun2, 12), label = sat2)
        assertEquals(DayStart(at(sun2, 4), DaySignal.SCREEN), wake)
        assertEquals(22L * 3_600_000L, wake!!.ms - at(sat2, 7))
    }

    @Test fun walkRecordsWhatStartedEachDay() {
        val (steps, screen) = evening()
        steps.active(sun, 9, 16, 60).active(sun, 16, 23).active(mon, 8, 20)
        screen.session(at(sun, 9, 10), 30)
        val days = DayRule.walk(sat, at(sat, 7), at(mon, 12), zone, screen.timeline(), DaySignal.STEPS, steps.fn)
        assertEquals(
            listOf(
                DayBounds(sat, at(sat, 7), at(sun, 9), DaySignal.STEPS),
                DayBounds(sun, at(sun, 9), at(mon, 8), DaySignal.SCREEN),
                DayBounds(mon, at(mon, 8), null, DaySignal.STEPS),
            ),
            days,
        )
    }

    /** The step rule's scenarios: the same answer without screen data, and with screen data that agrees. */
    @Test fun agreeingOrMissingScreenDataKeepsTheStepRule() {
        class Case(val steps: Steps, val label: LocalDate, val startHour: Int, val now: Long)
        val fri = LocalDate.of(2026, 3, 28)
        val oct = LocalDate.of(2026, 10, 24)
        val cases = listOf(
            Case(Steps().active(sat, 7, 22).active(sat, 22, 30, 900).active(sun, 13, 22), sat, 7, at(tue, 12)),
            Case(Steps().active(sat, 7, 23).active(sun, 7, 22), sat, 7, at(tue, 12)),
            Case(Steps().active(sat, 7, 19).at(sat, 19, 30).at(sat, 20, 10).at(sat, 21, 50).active(sat, 22, 27).active(sun, 10, 20), sat, 7, at(tue, 12)),
            Case(Steps().active(sat, 7, 23).at(sun, 3, 40).active(sun, 7, 22), sat, 7, at(tue, 12)),
            Case(Steps().active(sat, 7, 44), sat, 7, at(sun, 15, 59)),
            Case(Steps().active(sat, 7, 44), sat, 7, at(sun, 16)),
            Case(Steps().active(sat, 6, 21).active(sun, 5, 21), sat, 6, at(tue, 12)),
            Case(Steps().active(fri, 7, 24).active(fri.plusDays(1), 4, 20), fri, 7, at(fri.plusDays(1), 12)),
            Case(Steps().active(fri, 7, 25).active(fri.plusDays(1), 4, 20), fri, 7, at(fri.plusDays(1), 17)),
            Case(Steps().active(oct, 7, 26).active(oct.plusDays(1), 5, 20), oct, 7, at(oct.plusDays(1), 12)),
            Case(Steps().active(sat, 8, 18, 300).active(sun, 8, 18, 300), sat, 8, at(tue, 12)),
            Case(Steps().active(sat, 0, 48, 60).at(sat, 9, 90).at(sat, 13, 90).at(sat, 17, 90).at(sun, 9, 90), sat, 9, at(tue, 12)),
            Case(Steps().active(sat, 7, 23).at(sun, 7, 100), sat, 7, at(sun, 7, 20)),
            Case(Steps().active(sat, 7, 23).at(sun, 7, 99), sat, 7, at(sun, 7, 20)),
        )
        for ((i, c) in cases.withIndex()) {
            val start = DayRule.at(c.label, c.startHour, zone)
            val stepRule = DayRule.nextStart(c.label, start, c.now, zone, c.steps.fn)
            // A phone used for 20 minutes at the start of every busy hour, off the rest of the time.
            val agreeing = Screen().start(start - 3_600_000L)
            for (hour in c.steps.hours.filterValues { it >= DayRule.QUIET_STEPS }.keys.sorted()) {
                if (hour + 20 * 60_000L <= c.now) agreeing.session(hour, 20) else agreeing.on(hour)
            }
            assertEquals("case $i agreeing", stepRule, DayRule.nextStart(c.label, start, c.now, zone, c.steps.fn, agreeing.timeline()))
            assertEquals("case $i empty", stepRule, DayRule.nextStart(c.label, start, c.now, zone, c.steps.fn, ScreenTimeline.EMPTY))
            val tooLate = Screen().start(c.now - 60_000L).timeline()
            assertEquals("case $i too late", stepRule, DayRule.nextStart(c.label, start, c.now, zone, c.steps.fn, tooLate))
        }
    }

    @Test fun timelineJoinsBurstsAndEndsDeadSpansAtTheirLastEvent() {
        val t = Screen().start(at(sat, 8))
            .session(at(sat, 9), 2).session(at(sat, 9, 2, 30), 2) // 30 s apart: one session
            .session(at(sat, 10), 1)
            .on(at(sat, 11)) // killed with the screen on
            .start(at(sat, 14))
            .timeline(live = false)
        assertEquals(
            listOf(
                ScreenSession(at(sat, 9), at(sat, 9, 4, 30)),
                ScreenSession(at(sat, 10), at(sat, 10, 1)),
                ScreenSession(at(sat, 11), at(sat, 11)),
            ),
            t.sessions,
        )
        assertEquals(listOf(ScreenSpan(at(sat, 8), at(sat, 11)), ScreenSpan(at(sat, 14), at(sat, 14))), t.spans)
        assertTrue(t.covered(at(sat, 8), at(sat, 11)))
        assertFalse(t.covered(at(sat, 8), at(sat, 12)))
    }
}
