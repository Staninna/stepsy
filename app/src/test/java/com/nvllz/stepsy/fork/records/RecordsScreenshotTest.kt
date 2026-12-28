package com.nvllz.stepsy.fork.records

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.fork.LargeText
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.fork.data.RecordStats
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.fork.trends.TrendsFixtures
import com.nvllz.stepsy.fork.trends.TrendsFixtures.prefs
import com.nvllz.stepsy.fork.trends.TrendsFixtures.today
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h2400dp-xhdpi", application = android.app.Application::class)
class RecordsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val pad = PaddingValues(top = 8.dp, bottom = 16.dp)

    private fun state(scale: Int = 1, goal: Int = prefs.goal, streakToday: Boolean = true): RecordsState {
        val s = TrendsFixtures.series(scale)
        val days = s.steps.indices.mapNotNull { i -> s.steps[i].takeIf { it >= 0 }?.let { s.firstDay.plusDays(i.toLong()) to it } }
            .map { (d, v) -> if (streakToday && d > today.minusDays(5)) d to maxOf(v, goal) else d to v }
        val rnd = Random(5)
        val hourly = days.takeLast(200).map { (d, v) -> d to TrendsFixtures.slots(v, rnd) }
        return RecordsState(prefs.copy(goal = goal), today, RecordStats.compute(days, hourly, Goals.of(goal), prefs.firstDow, today))
    }

    private fun shot(name: String, dark: Boolean, s: RecordsState?) = compose.snap(name, dark) { RecordsScreen(s, contentPadding = pad, onOpenDay = {}, onOpenPeriod = { _, _ -> }) }

    @Test fun typicalLight() = shot("records", false, state())
    @Test fun typicalDark() = shot("records", true, state())
    @Test fun noStreakLight() = shot("records-no-streak", false, state(streakToday = false).let { it.copy(records = it.records!!.copy(currentStreak = null)) })
    @Test fun noGoalLight() = shot("records-no-goal", false, state(goal = 0))
    @Test fun emptyLight() = shot("records-empty", false, RecordsState(prefs, today, null))
    @Test fun emptyDark() = shot("records-empty", true, RecordsState(prefs, today, null))
    @Test fun loadingDark() = shot("records-loading", true, null)
    @Test fun bigLight() = shot("records-big", false, state(scale = 60))

    @Test fun newUserLight() {
        val days = listOf(today.minusDays(1) to 6_400, today to 3_100)
        shot("records-new-user", false, RecordsState(prefs, today, RecordStats.compute(days, emptyList(), prefs.goals, prefs.firstDow, today)))
    }

    @Test fun aLongWayLight() = shot("records-long-way", false, state(scale = 3))

    @Test fun rtlLight() = compose.snap("records-rtl", false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { RecordsScreen(state(), contentPadding = pad) }
    }

    @Test fun largeTextLight() = compose.snap("records-large-text", false) { LargeText { RecordsScreen(state(), contentPadding = pad) } }

    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    @Test fun landscapeDark() = shot("records-landscape", true, state())

    @Config(qualifiers = "w360dp-h2400dp-xhdpi")
    @Test fun narrowLight() = shot("records-narrow", false, state(scale = 8))
}
