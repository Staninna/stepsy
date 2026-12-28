package com.nvllz.stepsy.fork.live

import android.app.AlarmManager
import android.app.Application
import android.os.Handler
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, instrumentedPackages = ["com.nvllz.stepsy"])
class LiveCountTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private var stepBacks = 0
    private val live = LiveCount(ctx, Handler(Looper.getMainLooper())) { stepBacks++ }

    @Before fun setUp() = ShadowAlarmManager.setAutoSchedule(true)

    private fun later(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    @Test fun nothingBeforeTheFirstSteps() {
        assertEquals(false, live.walking)
        live.onSteps(0)
        assertEquals(false, live.walking)
    }

    @Test fun leavesThreeMinutesAfterTheLastSteps() {
        live.onSteps(12)
        assertEquals(true, live.walking)
        later(170)
        assertEquals(true to 0, live.walking to stepBacks)
        later(15)
        assertEquals(false to 1, live.walking to stepBacks)
    }

    @Test fun staysForAWholeWalkOnOneAlarm() {
        val alarms = shadowOf(ctx.getSystemService(AlarmManager::class.java))
        repeat(60) {
            live.onSteps(100)
            assertEquals(1, alarms.scheduledAlarms.size)
            later(60)
        }
        assertEquals(true to 0, live.walking to stepBacks)
        later(125)
        assertEquals(false to 1, live.walking to stepBacks)
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test fun aSecondWalkShowsItAgain() {
        live.onSteps(5)
        later(200)
        live.onSteps(5)
        assertEquals(true, live.walking)
        later(200)
        assertEquals(false to 2, live.walking to stepBacks)
    }

    @Test fun stopLeavesNoAlarm() {
        live.onSteps(5)
        live.stop()
        later(600)
        assertEquals(false to 0, live.walking to stepBacks)
    }
}
