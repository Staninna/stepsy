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
@Config(sdk = [30], qualifiers = "w411dp-h2200dp-xxhdpi", application = android.app.Application::class)
class SettingsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val state = SettingsState(goal = 8_000, versionName = "2.0.0", showDebug = true, fullBuild = false)

    private fun page(dark: Boolean, name: String = "settings", s: SettingsState = state) =
        compose.snap(name, dark) {
            SettingsContent(s, SettingsActions(), onBack = {}, setupCard = {
                SetupGapsCard(listOf(SetupGap.BATTERY, SetupGap.NOTIFICATIONS), {}, {})
            })
        }

    @Test fun light() = page(false)
    @Test fun dark() = page(true)

    @Config(qualifiers = "w360dp-h2200dp-xxhdpi")
    @Test fun narrow() = page(false, "settings-narrow", state.copy(imperial = true, theme = "dark"))

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun unitSheet() = compose.snap("settings-sheet-choice", false) {
        SheetFrame(behind = { SettingsContent(state, SettingsActions(), {}) }) {
            ChoiceSheetContent("Day starts at", listOf(22 to "22:00", 23 to "23:00", 0 to "00:00", 1 to "01:00", 2 to "02:00"), 0,
                "Steps before this hour count toward the previous day.") {}
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun unitSheetDark() = compose.snap("settings-sheet-choice", true) {
        SheetFrame(behind = { SettingsContent(state, SettingsActions(), {}) }) {
            ChoiceSheetContent("Unit system", listOf("metric" to "Metric", "imperial" to "Imperial"), "metric") {}
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun numberSheet() = compose.snap("settings-sheet-number", false) {
        SheetFrame(behind = { SettingsContent(state, SettingsActions(), {}) }) {
            NumberSheetContent("Height", listOf(NumberInput("5", "ft"), NumberInput("9", "in")), { true },
                onCancel = {}, onConfirm = {}, requestFocus = false)
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun numberSheetDark() = compose.snap("settings-sheet-number", true) {
        SheetFrame(behind = { SettingsContent(state, SettingsActions(), {}) }) {
            NumberSheetContent("Step length", listOf(NumberInput("72,63", "cm", allowDecimal = true)), { true },
                description = "Leave it empty to estimate it from your height.", onCancel = {}, onConfirm = {}, requestFocus = false)
        }
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun mockSheet() = compose.snap("settings-sheet-mock", false) {
        SheetFrame { MockDataContent({}, {}) }
    }
}
