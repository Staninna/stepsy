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
@Config(sdk = [30], qualifiers = "w411dp-h1300dp-xxhdpi", application = android.app.Application::class)
class BackupScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val on = BackupState(frequency = 1, nextBackup = "2026-12-14" to "03:00", retention = 3, locationPath = "Documents/Stepsy")

    private fun page(name: String, dark: Boolean, s: BackupState) =
        compose.snap(name, dark) { BackupContent(s, BackupActions(), onBack = {}) }

    @Test fun light() = page("backup", false, on)
    @Test fun dark() = page("backup", true, on)
    @Test fun off() = page("backup-off", false, BackupState())
    @Test fun offDark() = page("backup-off", true, BackupState())
    @Test fun busy() = page("backup-busy", false, on.copy(busy = true))

    @Config(qualifiers = "w360dp-h1300dp-xxhdpi")
    @Test fun narrow() = page("backup-narrow", false, on.copy(retention = 0))
}
