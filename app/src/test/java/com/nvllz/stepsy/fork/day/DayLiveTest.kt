package com.nvllz.stepsy.fork.day

import android.app.Application
import com.nvllz.stepsy.util.Database
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * The live labeler, driven with timestamps the way MotionService feeds it: steps into the wall
 * log and its slots, the label asked after every step, the rollover hook when the label changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class DayLiveTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = sat.plusDays(1)
    private val mon = sat.plusDays(2)
    private val slots = IntArray(Database.SLOT_COUNT)
    private var satTotal = 0

    @Before fun setUp() {
        env = DayTestEnv()
        DayStore.get(env.ctx).replaceDays(listOf(DayBounds(sat, at(sat, 7), null)))
    }

    @After fun tearDown() = env.close()

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) = DayRule.at(date, hour, zone) + minute * 60_000L

    /** What MotionService does per step event while Saturday is open. */
    private fun step(ms: Long, steps: Int) {
        WallLog.add(ms, steps)
        slots[DayRule.hourOfDay(ms, zone)] += steps
        satTotal += steps
    }

    /** MotionService's periodic write. */
    private fun save() {
        env.db.addEntry(sat.toString(), satTotal)
        WallLog.flush(env.ctx)
        env.db.saveSlots(sat.toString(), slots, (1L shl 24) - 1)
    }

    private fun label(ms: Long) = DayClock.label(ms)

    @Test fun rollsOverWhenTheWakingHourReaches100Steps() {
        for (h in 7..21) step(at(sat, h, 30), 600)
        for (h in 22..29) step(at(sat, 0, 30) + h * 3_600_000L, 900) // out until 06:00
        save()
        val beforeWaking = satTotal

        assertEquals("2026-12-05", label(at(sun, 12, 30)))
        assertEquals(at(sun, 16), DayClock.nextChangeMs(at(sun, 12, 30), zone))

        step(at(sun, 13, 5), 60)
        assertEquals("2026-12-05", label(at(sun, 13, 6)))
        step(at(sun, 13, 10), 50)
        assertEquals("2026-12-06", label(at(sun, 13, 11)))

        // The service saves the closing day with the waking steps in it, then hands over.
        save()
        DayHistory.onRollover(env.ctx, "2026-12-05", "2026-12-06", now = at(sun, 13, 11))

        assertEquals(beforeWaking, env.db.getSumSteps("2026-12-05", "2026-12-05"))
        assertEquals(110, env.db.getSumSteps("2026-12-06", "2026-12-06"))
        assertEquals(600, env.db.loadSlots("2026-12-05")[13])
        assertEquals(900, env.db.loadSlots("2026-12-05")[0])
        assertEquals(110, env.db.loadSlots("2026-12-06")[13])
        val store = DayStore.get(env.ctx)
        assertEquals(DayBounds(sat, at(sat, 7), at(sun, 13)), store.day(sat))
        assertEquals(DayBounds(sun, at(sun, 13), null, DaySignal.STEPS), store.openDay())

        assertEquals("2026-12-06", label(at(sun, 13, 12)))
        assertEquals(at(mon, 16), DayClock.nextChangeMs(at(sun, 14), zone))
        // Nothing more happens: Sunday falls back at 16:00 Monday.
        assertEquals("2026-12-06", label(at(mon, 15, 59)))
        assertEquals("2026-12-07", label(at(mon, 16)))
    }

    @Test fun offLeavesUpstreamInCharge() {
        DayClock.setDynamicSetting(env.ctx, false)
        assertEquals(null, label(at(sun, 12)))
        assertEquals(null, DayClock.nextChangeMs(at(sun, 12), zone))
        DayClock.setDynamicSetting(env.ctx, true)
        assertEquals("2026-12-05", label(at(sun, 12)))
    }
}
