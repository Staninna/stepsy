package com.nvllz.stepsy.fork.settings

import androidx.compose.ui.test.junit4.createComposeRule
import com.nvllz.stepsy.fork.snap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h1400dp-xxhdpi", application = android.app.Application::class)
class GoalsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val state = GoalsState(goal = 8_000, steps = 5_120, encouraging = true, thresholds = listOf(50, 85), progressInNotification = true)

    private fun page(name: String, dark: Boolean, s: GoalsState = state) =
        compose.snap(name, dark) { DailyGoalsContent(s, GoalsActions(), onBack = {}) }

    @Test fun light() = page("goals", false)
    @Test fun dark() = page("goals", true)

    @Test fun noGoal() = page("goals-none", false, GoalsState(goal = 0, steps = 3_400))
    @Test fun noGoalDark() = page("goals-none", true, GoalsState(goal = 0, steps = 3_400))

    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    @Test fun narrow() = page("goals-narrow", false, state.copy(goal = 12_345, thresholds = listOf(85), blocked = setOf("encouraging_reminders")))

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun channels() = compose.snap("goals-sheet-channels", false) {
        SheetFrame(behind = { DailyGoalsContent(state, GoalsActions(), {}) }) {
            ChannelsContent(channelsFor(false), setOf("daily_goal_notifications"), {})
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun channelsDark() = compose.snap("goals-sheet-channels", true) {
        SheetFrame(behind = { DailyGoalsContent(state, GoalsActions(), {}) }) {
            ChannelsContent(channelsFor(true), emptySet(), {})
        }
    }
}
