package com.nvllz.stepsy.fork.widget

import android.os.Bundle
import com.nvllz.stepsy.fork.day.DayStore
import com.nvllz.stepsy.fork.day.DayTestEnv
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Util
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** What the widgets read, when they redraw and when the ring turns wide. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = android.app.Application::class)
class WidgetContentTest {
    private lateinit var env: DayTestEnv
    private lateinit var today: LocalDate

    @Before fun setUp() {
        env = DayTestEnv()
        today = LocalDate.parse(Util.todayDateString())
        AppPreferences.isPaused = false
    }

    @After fun tearDown() = env.close()

    @Test fun theWeekHasTheGoalOfEachDayAndTheLiveCount() {
        env.db.addEntry(today.minusDays(1).toString(), 8_500)
        env.db.addEntry(today.minusDays(4).toString(), 8_500)
        env.db.addEntry(today.minusDays(7).toString(), 20_000) // a day too old
        DayStore.get(env.ctx).replaceGoals(mapOf(LocalDate.of(1970, 1, 1) to 8_000, today.minusDays(2) to 9_000))
        val week = ForkWidgetContent.current(env.ctx, 9_200, WidgetConfigType.RING).week
        assertEquals((6L downTo 0L).map { today.minusDays(it) }, week.map { it.date })
        assertEquals(listOf(0, 0, 8_500, 0, 0, 8_500, 9_200), week.map { it.steps })
        assertEquals(listOf(false, false, true, false, false, false, true), week.map { it.reached })
    }

    @Test fun aPauseOrAPastDayRedrawsOnce() {
        ForkWidgets.changed(env.ctx, 100)
        assertFalse(ForkWidgets.changed(env.ctx, 100))
        assertFalse(ForkWidgets.changed(env.ctx, 160)) // steps are upstream's own check
        AppPreferences.isPaused = true
        assertTrue(ForkWidgets.changed(env.ctx, 160))
        assertFalse(ForkWidgets.changed(env.ctx, 160))
        env.db.addEntry(today.minusDays(3).toString(), 4_000)
        assertTrue(ForkWidgets.changed(env.ctx, 160))
        assertFalse(ForkWidgets.changed(env.ctx, 160))
    }

    @Test fun onlyAWideRingShowsTheWeek() {
        fun size(minW: Int, maxW: Int, minH: Int, maxH: Int) = ForkWidgetSize.from(
            Bundle().apply {
                putInt("appWidgetMinWidth", minW); putInt("appWidgetMaxWidth", maxW)
                putInt("appWidgetMinHeight", minH); putInt("appWidgetMaxHeight", maxH)
            },
            WidgetConfigType.RING,
        )
        assertFalse(ForkWidgetSize.of(WidgetConfigType.RING).wide)
        assertFalse(size(150, 260, 100, 190).wide) // two by two
        assertFalse(size(215, 400, 100, 190).wide) // three by two
        assertFalse(size(290, 520, 210, 390).wide) // four by four
        assertTrue(size(290, 520, 100, 190).wide) // four by two
    }
}
