package com.nvllz.stepsy.fork.widget

import androidx.compose.ui.test.junit4.createComposeRule
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The configure screen per widget type. Tall window so every option shows in one PNG. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h1500dp-xxhdpi", application = android.app.Application::class)
class WidgetConfigScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(type: WidgetConfigType, dark: Boolean) =
        compose.snap("widget-config-${type.name.lowercase()}", dark) {
            ForkWidgetConfigScreen(
                type = type,
                appWidgetId = 1,
                initial = WidgetConfigValues(stepCountFormat = type.defaultStepCountFormat),
                onSave = {},
                sample = { _, steps -> ForkWidgetContent(steps, "8.93 km", 10_000) },
            )
        }

    @Test fun ringLight() = shot(WidgetConfigType.RING, false)
    @Test fun ringDark() = shot(WidgetConfigType.RING, true)
    @Test fun iconLight() = shot(WidgetConfigType.ICON, false)
    @Test fun iconDark() = shot(WidgetConfigType.ICON, true)
    @Test fun compactLight() = shot(WidgetConfigType.COMPACT, false)
    @Test fun compactDark() = shot(WidgetConfigType.COMPACT, true)
    @Test fun plainLight() = shot(WidgetConfigType.PLAIN, false)
    @Test fun plainDark() = shot(WidgetConfigType.PLAIN, true)
}

/** sdk 33 shows the wallpaper-colors switch, which only exists on Android 12+. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h1500dp-xxhdpi", application = android.app.Application::class)
class WidgetConfigDynamicScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(dark: Boolean) = compose.snap("widget-config-icon-dynamic", dark) {
        ForkWidgetConfigScreen(
            type = WidgetConfigType.ICON,
            appWidgetId = 2,
            initial = WidgetConfigValues(stepCountFormat = WidgetConfigType.ICON.defaultStepCountFormat),
            onSave = {},
            sample = { _, steps -> ForkWidgetContent(steps, "8.93 km", 10_000) },
        )
    }

    @Test fun light() = shot(false)
    @Test fun dark() = shot(true)
}
