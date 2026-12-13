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
class AboutScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun page(name: String, dark: Boolean) = compose.snap(name, dark) { AboutContent("2.0.0", {}, {}) }

    @Test fun light() = page("about", false)
    @Test fun dark() = page("about", true)

    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    @Test fun narrow() = page("about-narrow", false)
}
