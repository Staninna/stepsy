package com.nvllz.stepsy.fork

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.nvllz.stepsy.fork.theme.ForkTheme
import java.io.File

/**
 * Renders [content] in the fork theme and writes app/build/fork-screenshots/<name>-<light|dark>.png.
 *
 * Screenshot test classes use:
 *   @RunWith(RobolectricTestRunner::class)
 *   @GraphicsMode(GraphicsMode.Mode.NATIVE)
 *   @Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
 * sdk 30 makes ForkTheme use its fallback palette (Robolectric's wallpaper colors are grey), and the
 * plain Application keeps Stepsy's App.onCreate (services, DataStore) out of the test.
 * [before] touches the screen before the picture.
 */
fun ComposeContentTestRule.snap(name: String, dark: Boolean, before: () -> Unit = {}, content: @Composable () -> Unit) {
    setContent {
        ForkTheme(uiModeOverride = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO, drawBackground = true) {
            content()
        }
    }
    waitForIdle()
    before()
    waitForIdle()
    val bitmap = onRoot().captureToImage().asAndroidBitmap()
    val dir = File("build/fork-screenshots").apply { mkdirs() }
    File(dir, "$name-${if (dark) "dark" else "light"}.png").outputStream().use {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
}

/** [content] at the font size of Android's largest text. */
@Composable
fun LargeText(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f), content = content)
}
