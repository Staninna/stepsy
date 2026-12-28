package com.nvllz.stepsy.fork.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.data.TodayStats
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.ui.components.ToastMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class HomeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 12) // a Saturday

    private val typicalSlots = IntArray(24).also {
        it[7] = 420; it[8] = 1_310; it[9] = 260; it[10] = 180; it[11] = 540; it[12] = 1_820
        it[13] = 760; it[14] = 330
    }

    /** Four usual Saturdays, seen from [from] o'clock. */
    private fun curve(from: Int = 0) = TodayStats.usualCurve(
        listOf(0.8, 1.0, 1.15, 1.5).map { f -> IntArray(36) { h -> if (h in 7..21) (f * (380 + 90 * (h % 5))).toInt() else 0 } }, from * 60, 24,
    )

    private fun history(goal: Int) = (1..40).associate { d ->
        today.minusDays(d.toLong()) to listOf(9_200, 7_400, 11_050, 6_100, 8_600, 4_300, 12_400)[d % 7]
    }.let { it + mapOf(today.minusDays(1) to goal + 400, today.minusDays(2) to goal + 1_000) }

    private fun state(
        steps: Int = typicalSlots.sum(),
        goal: Int = 8_000,
        day: LocalDate = today,
        totals: Map<LocalDate, Int> = history(goal),
        hourly: HourlyData? = HourlyData(typicalSlots, firstHour = 0, currentSlot = 14, currentMinute = 20, usual = curve()),
        usual: TodayStats.Usual? = TodayStats.Usual(today = steps, usual = steps - 1_240, days = 8),
        streak: Int = 4,
        paused: Boolean = false,
        blocked: Boolean = false,
        line: Boolean = true,
        activeHours: Int? = 5,
        distance: String = "4.21 km",
        calories: String = "268 kcal",
        goalEta: String? = "18:40",
        bestBefore: Int? = 14_210,
    ) = TodayState(
        today = today,
        day = day,
        dateLabel = if (day == today) "Sat, 12 Dec 2026" else "Wed, 9 Dec 2026",
        steps = steps,
        goal = goal,
        distance = distance,
        calories = calories,
        streak = streak,
        week = weekOf(day, DayOfWeek.MONDAY),
        totals = totals + (today to (if (day == today) steps else totals[today] ?: 0)),
        minDate = today.minusDays(60),
        firstDayOfWeek = DayOfWeek.MONDAY,
        paused = paused,
        stepsBlocked = blocked,
        activeHours = activeHours,
        usual = usual,
        usualTime = "14:20",
        goalEta = goalEta,
        bestBefore = bestBefore,
        hourly = hourly,
        chartLine = line,
    )

    @Composable
    private fun Home(state: TodayState) {
        HomeScaffold(
            tab = HomeTab.TODAY,
            onTab = {},
            title = if (state.isToday) "Today" else "Wednesday",
            subtitle = state.dateLabel,
            subtitleNote = state.span,
            actions = {
                IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_fork_home_calendar), null) }
                IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_fork_home_settings), null) }
                IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_fork_home_more), null) }
            },
        ) { _, padding -> TodayScreen(state, TodayActions(), contentPadding = padding) }
    }

    // The hour chart sits under the ring without scrolling, also with counting paused.
    @Test fun pausedLight() = shot("today-paused", false) { Home(state(paused = true)) }
    @Test fun pausedDark() = shot("today-paused", true) { Home(state(paused = true)) }
    @Test fun newBestLight() = shot("today-new-best", false) { Home(reached().copy(bestBefore = 9_100)) }
    @Test fun barsLight() = shot("today-bars", false) { Home(state(line = false)) }
    @Test fun noUsualLight() = shot("today-no-usual", false) { Home(state(usual = null, goalEta = null, hourly = HourlyData(typicalSlots, 0, 14, 20))) }

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun largeTextLight() = shot("today-large-text", false) { com.nvllz.stepsy.fork.LargeText { Home(state()) } }
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun landscapeDark() = shot("today-landscape", true) { Home(state()) }

    private fun shot(name: String, dark: Boolean, content: @Composable () -> Unit) = compose.snap("home-$name", dark, content = content)

    // The shell with Today, first screen as it opens.
    @Test fun typicalLight() = shot("today", false) { Home(state()) }
    @Test fun typicalDark() = shot("today", true) { Home(state()) }

    // The whole Today column on a tall screen, to see every card at once.
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun fullLight() = shot("today-full", false) { Home(state()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun fullDark() = shot("today-full", true) { Home(state()) }

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun reachedLight() = shot("today-reached", false) { Home(reached()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun reachedDark() = shot("today-reached", true) { Home(reached()) }

    private fun reached() = state(steps = 9_812, streak = 5, activeHours = 7, distance = "6.43 km", calories = "412 kcal",
        hourly = HourlyData(typicalSlots.copyOf().also { it[15] = 2_100; it[16] = 112 }, 0, 16, 40, curve()),
        usual = TodayStats.Usual(9_812, 6_900, 8))

    // The sleep-based day: today began at 07:00; a past day ran from 07:00 to 13:00 the next afternoon.
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun spanLight() = shot("today-span", false) { Home(sinceSeven()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun spanDark() = shot("today-span", true) { Home(sinceSeven()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun nightOutLight() = shot("today-night-out", false) { Home(nightOut()) }
    // Today began at 09:00 because the phone was unlocked then; the hint says so.
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun spanByScreenLight() = shot("today-span-screen", false) { Home(sinceNine()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun spanByScreenDark() = shot("today-span-screen", true) { Home(sinceNine()) }

    private fun sinceSeven() = state(
        hourly = HourlyData(IntArray(24) { typicalSlots[(it + 7) % 24] }, firstHour = 7, currentSlot = 7, currentMinute = 20, usual = curve(7)),
    ).copy(span = "Since 07:00")

    private fun sinceNine() = state(
        hourly = HourlyData(IntArray(24) { typicalSlots[(it + 9) % 24] }, firstHour = 9, currentSlot = 5, currentMinute = 20, usual = curve(9)),
    ).copy(span = "Since 09:00 · first phone use")

    private fun nightOut() = state(
        day = LocalDate.of(2026, 12, 9), steps = 21_340, usual = null,
        hourly = HourlyData(IntArray(30) { h -> if (h < 15) 650 else if (h < 23) 1_100 else 0 }, firstHour = 7),
    ).copy(span = "07:00 – 13:00")

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun emptyLight() = shot("today-empty", false) { Home(empty()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun emptyDark() = shot("today-empty", true) { Home(empty()) }

    private fun empty() = state(
        steps = 0, totals = emptyMap(), hourly = HourlyData(IntArray(24), 0, 9), usual = null,
        streak = 0, activeHours = null, distance = "0.00 km", calories = "0 kcal",
    )

    // Long numbers on a narrow phone, paused and with step counting blocked.
    @Config(qualifiers = "w360dp-h2000dp-xxhdpi")
    @Test fun narrowLight() = shot("today-narrow", false) { Home(narrow()) }
    @Config(qualifiers = "w360dp-h2000dp-xxhdpi")
    @Test fun narrowDark() = shot("today-narrow", true) { Home(narrow()) }

    private fun narrow() = state(
        steps = 123_456, goal = 100_000, paused = true, blocked = true, streak = 128, activeHours = 18,
        distance = "94.06 km", calories = "5,240 kcal", usual = TodayStats.Usual(123_456, 125_900, 8),
        hourly = HourlyData(IntArray(24) { 4_000 + it * 300 }, 0, 20),
    )

    // A past day: no pause button or pace card, line chart.
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun pastLight() = shot("today-past", false) { Home(past()) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun pastDark() = shot("today-past", true) { Home(past()) }

    private fun past() = state(
        day = today.minusDays(3), steps = 11_050, usual = null,
        hourly = HourlyData(typicalSlots.copyOf().also { it[17] = 2_400; it[18] = 1_900; it[19] = 600 }, 0, null, usual = curve()),
    )

    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun noGoalLight() = shot("today-nogoal", false) { Home(state(goal = 0, streak = 0, usual = null)) }
    @Config(qualifiers = "w411dp-h2000dp-xxhdpi")
    @Test fun noGoalDark() = shot("today-nogoal", true) { Home(state(goal = 0, streak = 0, usual = null)) }

    @Test fun editSheetLight() = shot("edit-sheet", false) { Sheet { EditStepsContent(6_420, "Today", {}, {}) } }
    @Test fun editSheetDark() = shot("edit-sheet", true) { Sheet { EditStepsContent(6_420, "Today", {}, {}) } }

    @Test fun calendarSheetLight() = shot("calendar-sheet", false) { Sheet { CalendarSheetContent(state(), {}) } }
    @Test fun calendarSheetDark() = shot("calendar-sheet", true) { Sheet { CalendarSheetContent(state(), {}) } }

    @Test fun toastLight() = shot("toast", false) { Toasts() }
    @Test fun toastDark() = shot("toast", true) { Toasts() }

    /** Sheet content on the bottom sheet's surface, pinned to the bottom like the real sheet. */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(top = 32.dp)) { content() }
            }
        }
    }

    @Composable
    private fun Toasts() {
        Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            ForkToast(ToastMessage("Step count updated", ToastKind.SUCCESS, 1, 2_500), {})
            ForkToast(ToastMessage("Please enter a valid number", ToastKind.ERROR, 2, 2_500), {})
            ForkToast(ToastMessage("Step counting paused until 18:00", ToastKind.INFO, 3, 2_500), {})
        }
    }
}
