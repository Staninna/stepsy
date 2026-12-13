package com.nvllz.stepsy.fork.settings

import androidx.compose.ui.test.junit4.createComposeRule
import com.nvllz.stepsy.fork.snap
import com.nvllz.stepsy.ui.announcement.AnnouncementContent
import com.nvllz.stepsy.ui.announcement.Kind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class PauseScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun pause(name: String, dark: Boolean) = compose.snap(name, dark) {
        SheetFrame { PauseOptionsContent(resumeAt = { m -> "%02d:%02d".format(14 + (m + 10) / 60, (m + 10) % 60) }, {}, {}, {}) }
    }

    @Test fun light() = pause("pause", false)
    @Test fun dark() = pause("pause", true)

    @Config(qualifiers = "w360dp-h740dp-xxhdpi")
    @Test fun narrow() = pause("pause-narrow", false)

    @Test fun announcement() = compose.snap("settings-announcement", false) {
        SheetFrame { AnnouncementContentView(Kind.ANNOUNCEMENT, AnnouncementContent.current, {}, null, {}, {}) }
    }

    @Test fun announcementDark() = compose.snap("settings-announcement", true) {
        SheetFrame { AnnouncementContentView(Kind.ANNOUNCEMENT, AnnouncementContent.current, {}, null, {}, {}) }
    }

    @Test fun star() = compose.snap("settings-star", false) {
        SheetFrame { AnnouncementContentView(Kind.STAR, null, {}, null, {}, {}) }
    }

    @Test fun starDark() = compose.snap("settings-star", true) {
        SheetFrame { AnnouncementContentView(Kind.STAR, null, {}, null, {}, {}) }
    }
}
