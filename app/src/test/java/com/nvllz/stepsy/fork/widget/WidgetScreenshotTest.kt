package com.nvllz.stepsy.fork.widget

import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** sdk 30: the fork's fixed palette, the one phones below Android 12 get. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class WidgetScreenshotTest {
    private fun values(type: WidgetConfigType) = WidgetConfigValues(stepCountFormat = type.defaultStepCountFormat)

    @Test fun widgets() {
        for (dark in listOf(false, true)) {
            WidgetConfigType.entries.forEach { type ->
                WidgetRender.single(type.name.lowercase(), type, values(type), dark)
            }
            WidgetRender.variants("variants", dark, values(WidgetConfigType.RING))
            WidgetRender.rings(dark, values(WidgetConfigType.RING))
        }
    }
}

/** sdk 33 with dynamic colors on: the system palette path (Robolectric's default wallpaper colors). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class WidgetDynamicScreenshotTest {
    private fun values(type: WidgetConfigType) =
        WidgetConfigValues(stepCountFormat = type.defaultStepCountFormat, useDynamicColors = true)

    @Test fun widgets() {
        for (dark in listOf(false, true)) {
            WidgetConfigType.entries.forEach { type ->
                WidgetRender.single("${type.name.lowercase()}-dynamic", type, values(type), dark)
            }
            WidgetRender.variants("variants-dynamic", dark, values(WidgetConfigType.RING))
            WidgetRender.pickerPreviews(dark)
        }
    }
}
