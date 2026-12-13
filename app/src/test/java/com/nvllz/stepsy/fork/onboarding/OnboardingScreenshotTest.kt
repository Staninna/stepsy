package com.nvllz.stepsy.fork.onboarding

import androidx.compose.ui.test.junit4.createComposeRule
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.util.TrackingAccess.Ask
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class OnboardingScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun page(name: String, dark: Boolean, s: OnboardingState) =
        compose.snap("onboarding-$name", dark) { OnboardingContent(s, OnboardingActions()) }

    private val welcome = OnboardingState(index = 0)
    private val steps = OnboardingState(index = 1, canTrack = true, steps = 1_284)
    private val pocket = OnboardingState(index = 2, batteryTried = true, batteryRoute = 0)
    private val body = OnboardingState(index = 3)
    private val goal = OnboardingState(index = 4, goal = 7_000, askNotifications = true)

    @Test fun welcomeLight() = page("welcome", false, welcome)
    @Test fun welcomeDark() = page("welcome", true, welcome)
    @Test fun stepsLight() = page("steps", false, steps)
    @Test fun stepsDark() = page("steps", true, steps)
    @Test fun stepsDenied() = page("steps-denied", false, OnboardingState(index = 1, stepsAsk = Ask.DENIED))
    @Test fun pocketLight() = page("pocket", false, pocket)
    @Test fun pocketDark() = page("pocket", true, pocket)
    @Test fun bodyLight() = page("body", false, body)
    @Test fun bodyDark() = page("body", true, body)
    @Test fun goalLight() = page("goal", false, goal)
    @Test fun goalDark() = page("goal", true, goal)

    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @Test fun welcomeNarrow() = page("welcome-narrow", false, welcome.copy(hasSensor = false))

    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @Test fun goalNarrow() = page("goal-narrow", true, goal.copy(goal = 12_500, imperial = true))
}
