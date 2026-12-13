package com.nvllz.stepsy.fork.day

import android.app.Application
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
 * A full history re-split (the setting turned on, an import) with screen events for some nights:
 * the covered night splits by the screen, the others by steps.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class ScreenHistoryTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private lateinit var first: LocalDate
    private lateinit var desk: LocalDate

    @Before fun setUp() {
        env = DayTestEnv(dayStartHour = 0)
        first = LocalDate.now(zone).minusDays(4)
        desk = first.plusDays(2)
        val hours = sortedMapOf<Long, Int>()
        fun active(date: LocalDate, from: Int, to: Int, steps: Int) {
            for (h in from until to) hours[at(date, h)] = (hours[at(date, h)] ?: 0) + steps
        }
        // Up at 07:00 and walking until 23:00, then two mornings at the desk (60 steps an hour)
        // until 16:00, walking again until 23:00.
        active(first, 7, 23, 600)
        for (d in listOf(first.plusDays(1), desk)) {
            active(d, 9, 16, 60)
            active(d, 16, 23, 600)
        }
        val slots = LinkedHashMap<String, IntArray>()
        for ((ms, steps) in hours) slots.getOrPut(DayRule.dateOf(ms, zone).toString()) { IntArray(24) }[DayRule.hourOfDay(ms, zone)] += steps
        env.db.clearAllAndInsert(slots.map { (date, s) -> date to s.sum() }, slots, emptyList())
    }

    @After fun tearDown() = env.close()

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) = DayRule.at(date, hour, zone) + minute * 60_000L

    /** Screen recorded from the second evening on: off at 23:30, unlocked 09:10 at the desk. */
    private fun recordSecondNight() {
        val store = DayStore.get(env.ctx)
        val evening = desk.minusDays(1)
        store.addScreen(at(evening, 12), ScreenTimeline.START)
        store.addScreen(at(evening, 12), ScreenTimeline.OFF)
        store.addScreen(at(evening, 23), ScreenTimeline.ON)
        store.addScreen(at(evening, 23, 30), ScreenTimeline.OFF)
        store.addScreen(at(desk, 9, 10), ScreenTimeline.ON)
        store.addScreen(at(desk, 9, 10), ScreenTimeline.UNLOCK)
        store.addScreen(at(desk, 9, 40), ScreenTimeline.OFF)
    }

    @Test fun reSplitUsesTheScreenWhereItWasRecorded() {
        DayHistory.switchRule(env.ctx, dynamic = true)
        val store = DayStore.get(env.ctx)
        // No screen data yet: both desk mornings run to 16:00.
        assertEquals(DayBounds(first.plusDays(1), at(first.plusDays(1), 16), at(desk, 16), DaySignal.CUTOFF), store.day(first.plusDays(1)))

        recordSecondNight()
        DayHistory.switchRule(env.ctx, dynamic = true)
        assertEquals(DayBounds(first.plusDays(1), at(first.plusDays(1), 16), at(desk, 9), DaySignal.CUTOFF), store.day(first.plusDays(1)))
        assertEquals(at(desk, 9), store.day(desk)?.startMs)
        assertEquals(DaySignal.SCREEN, store.day(desk)?.startBy)
        // The desk morning's steps belong to the desk day: 7 hours of 60 from 09:00, then the walk.
        assertEquals(7 * 60 + 7 * 600, env.db.getSumSteps(desk.toString(), desk.toString()))
        // The first night has no screen data and keeps the step rule.
        assertEquals(DayBounds(first, at(first, 7), at(first.plusDays(1), 16)), store.day(first))
    }

    @Test fun importReSplitUsesTheScreenToo() {
        recordSecondNight()
        DayHistory.afterImport(env.ctx) { 0 }
        assertEquals(DayStart(at(desk, 9), DaySignal.SCREEN), DayStore.get(env.ctx).day(desk)?.let { DayStart(it.startMs, it.startBy!!) })
    }
}
