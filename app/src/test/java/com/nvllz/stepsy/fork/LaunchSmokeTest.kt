package com.nvllz.stepsy.fork

import androidx.test.core.app.ActivityScenario
import com.nvllz.stepsy.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Starts the real app (App.onCreate, MainActivity, the fork home) and fails on any crash. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LaunchSmokeTest {
    @Test fun mainActivityStarts() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { }
        }
    }
}
