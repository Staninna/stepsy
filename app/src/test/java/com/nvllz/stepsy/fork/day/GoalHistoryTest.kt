package com.nvllz.stepsy.fork.day

import android.app.Application
import androidx.datastore.preferences.core.edit
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.util.AppPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Which goal is written down for which day, from the update on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class, instrumentedPackages = ["com.nvllz.stepsy"]) // for the test's clock
class GoalHistoryTest {
    private lateinit var env: DayTestEnv
    private val mon = LocalDate.of(2026, 12, 7)

    @Before fun setUp() {
        env = DayTestEnv()
        DayClock.setDynamicSetting(env.ctx, false)
        env.clock(mon, 12)
        goal(8_000)
    }

    @After fun tearDown() = env.close()

    private fun goal(steps: Int) = runBlocking { AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.DAILY_GOAL_TARGET] = steps } }

    private fun history() {
        for (d in 1..30L) env.db.addEntry(mon.minusDays(d).toString(), 8_500)
    }

    @Test fun theUpdateGivesEveryDaySoFarTheGoalOfNow() {
        history()
        assertEquals(Goals.of(8_000), GoalHistory.read(env.ctx)) // reading writes nothing
        assertTrue(DayStore.get(env.ctx).goals().isEmpty())
        GoalHistory.sync(env.ctx)
        assertEquals(mapOf(Goals.START to 8_000), DayStore.get(env.ctx).goals())
    }

    @Test fun aLaterChangeLeavesTheOldDaysAlone() {
        history()
        GoalHistory.sync(env.ctx)
        env.clock(mon.plusDays(3), 12)
        goal(10_000)
        val goals = GoalHistory.sync(env.ctx)
        assertEquals(8_000, goals.on(mon.plusDays(2)))
        assertEquals(10_000, goals.on(mon.plusDays(3)))
        DayStore.reset() // as after a restart
        assertEquals(goals, GoalHistory.read(env.ctx))
    }

    @Test fun aNewPhoneStartsWithTheGoalOfTheSetup() {
        GoalHistory.sync(env.ctx, 10_000)
        env.db.addEntry(mon.toString(), 500) // today only
        assertEquals(Goals.of(6_000), GoalHistory.sync(env.ctx, 6_000))
    }

    @Test fun anImportOnAFreshInstallMeasuresItsDaysByItsGoal() {
        GoalHistory.sync(env.ctx, 10_000)
        history()
        goal(7_000)
        GoalHistory.afterImport(env.ctx)
        assertEquals(Goals.of(7_000), GoalHistory.read(env.ctx))
    }
}
