@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nvllz.stepsy.fork.trends

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.fork.LargeText
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.fork.trends.TrendsFixtures.noActions
import com.nvllz.stepsy.fork.trends.TrendsFixtures.prefs
import com.nvllz.stepsy.fork.trends.TrendsFixtures.state
import com.nvllz.stepsy.fork.trends.TrendsFixtures.today
import com.nvllz.stepsy.util.ReportKind
import com.nvllz.stepsy.util.ReportPeriod
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h2400dp-xhdpi", application = android.app.Application::class)
class TrendsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val pad = PaddingValues(top = 8.dp, bottom = 16.dp)
    private fun week() = ReportPeriod.containing(ReportKind.WEEK, today, prefs.firstDow)
    private fun month() = ReportPeriod.containing(ReportKind.MONTH, today.minusMonths(1), prefs.firstDow)
    private fun year() = ReportPeriod.containing(ReportKind.YEAR, today.minusYears(1), prefs.firstDow)
    private fun custom() = ReportPeriod(ReportKind.CUSTOM, today.minusDays(29), today)

    private fun shot(name: String, dark: Boolean, s: TrendsState?) =
        compose.snap(name, dark) { TrendsScreen(s, noActions, contentPadding = pad) }

    @Test fun weekLight() = shot("trends-week", false, state(week()))
    @Test fun weekDark() = shot("trends-week", true, state(week()))
    @Test fun monthLight() = shot("trends-month", false, state(month()))
    @Test fun monthDark() = shot("trends-month", true, state(month()))
    @Test fun yearLight() = shot("trends-year", false, state(year()))
    @Test fun yearDark() = shot("trends-year", true, state(year()))
    @Test fun customLight() = shot("trends-custom", false, state(custom()))
    @Test fun customDark() = shot("trends-custom", true, state(custom()))

    @Test fun gapWeekLight() {
        val p = ReportPeriod.week(LocalDate.of(2025, 10, 6))
        shot("trends-empty-period", false, state(p))
    }

    @Test fun noHistoryLight() = shot("trends-no-history", false, state(week(), data = null, firstDate = null))
    @Test fun noHistoryDark() = shot("trends-no-history", true, state(week(), data = null, firstDate = null))
    @Test fun loadingLight() = shot("trends-loading", false, null)

    @Test fun noGoalNoHourlyLight() {
        val p = ReportPeriod.containing(ReportKind.MONTH, today, prefs.firstDow)
        shot("trends-no-goal", false, state(p, TrendsFixtures.data(p, goal = 0, hourly = false)).copy(prefs = prefs.copy(goal = 0, hourlyOn = false)))
    }

    @Test fun bigNumbersLight() {
        val p = year()
        shot("trends-big", false, state(p, TrendsFixtures.data(p, TrendsFixtures.series(scale = 40))))
    }

    @Test fun hoursLight() = hours("trends-month-hours", false)
    @Test fun hoursDark() = hours("trends-month-hours", true)

    private fun hours(name: String, dark: Boolean) = compose.snap(name, dark, before = {
        compose.onNodeWithText("Hours").performClick()
    }) { TrendsScreen(state(month()), noActions, contentPadding = pad) }

    @Test fun selectedDayLight() = compose.snap("trends-week-selected", false, before = {
        compose.onNodeWithContentDescription("Mon, Mar 9", substring = true).performClick()
    }) { TrendsScreen(state(week()), noActions, contentPadding = pad) }

    @Test fun largeTextLight() = compose.snap("trends-large-text", false) { LargeText { TrendsScreen(state(month()), noActions, contentPadding = pad) } }

    @Config(qualifiers = "w891dp-h411dp-xhdpi")
    @Test fun landscapeDark() = shot("trends-landscape", true, state(week()))

    @Config(qualifiers = "w360dp-h2400dp-xhdpi")
    @Test fun narrowLight() {
        val p = month()
        shot("trends-narrow", false, state(p, TrendsFixtures.data(p, TrendsFixtures.series(scale = 4))))
    }

    @Test fun rtlLight() = compose.snap("trends-rtl", false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            TrendsScreen(state(week()), noActions, contentPadding = pad)
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    @Test fun rangePickerLight() = compose.snap("trends-range-picker", false) {
        val s = rememberRangeState(TrendsFixtures.first, today, custom())
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) { RangePickerContent(s, TrendsFixtures.first, today, 30) }
    }
}
