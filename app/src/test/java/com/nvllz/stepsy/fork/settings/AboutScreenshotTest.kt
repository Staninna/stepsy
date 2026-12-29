package com.nvllz.stepsy.fork.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.fork.theme.ForkTheme
import org.junit.Assert.assertEquals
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

    @Test fun theVersionOpensTheForksNotesAndTheRestTheOriginal() {
        val opened = mutableListOf<String>()
        compose.setContent { ForkTheme { AboutContent("2.0.0", {}) { opened += it } } }
        compose.onNodeWithText("2.0.0", substring = true).performClick()
        compose.onNodeWithText("Original on GitHub").performClick()
        compose.onNodeWithText("Source code").performClick()
        assertEquals(listOf("https://github.com/Staninna/stepsy/releases", "https://github.com/nvllz/stepsy", "https://github.com/nvllz/stepsy"), opened)
    }
}
