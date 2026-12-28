package com.nvllz.stepsy.fork.count

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepReadingTest {
    private val hour = 3_600_000L
    private val saved = StepReading(value = 5_000, boot = 7, elapsedMs = 10 * hour, date = "2026-12-28", steps = 1_200)

    private fun baseline(
        boot: Int = 7,
        elapsed: Long = 11 * hour,
        date: String = "2026-12-28",
        steps: Int = 1_200,
        paused: Boolean = false,
    ) = saved.baseline(boot, elapsed, date, steps, paused)

    @Test fun countsOnWithinTheSameBoot() = assertEquals(5_000, baseline())

    @Test fun aRebootStartsOver() {
        assertEquals(StepReading.NONE, baseline(boot = 8))
        // A phone that doesn't count its boots still shows one through its uptime.
        assertEquals(StepReading.NONE, baseline(elapsed = 9 * hour))
        assertEquals(StepReading.NONE, saved.copy(boot = -1).baseline(-1, 11 * hour, "2026-12-28", 1_200, false))
    }

    @Test fun aPauseStartsOver() = assertEquals(StepReading.NONE, baseline(paused = true))

    @Test fun anotherCountStartsOver() {
        assertEquals(StepReading.NONE, baseline(steps = 1_201))
        assertEquals(StepReading.NONE, baseline(date = "2026-12-27"))
    }

    @Test fun afterADayTheStepsBelongNowhere() {
        assertEquals(5_000, baseline(elapsed = 34 * hour))
        assertEquals(StepReading.NONE, baseline(elapsed = 34 * hour + 1))
    }

    @Test fun textRoundTrip() {
        assertEquals(saved, StepReading.parse(saved.encode()))
        assertNull(StepReading.parse(""))
        assertNull(StepReading.parse("5;7;x;2026-12-28;1"))
        assertNull(StepReading.parse("5;7;1"))
    }
}
