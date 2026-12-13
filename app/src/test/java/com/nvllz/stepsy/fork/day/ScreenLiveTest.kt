package com.nvllz.stepsy.fork.day

import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.nvllz.stepsy.util.AppPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/**
 * The screen receiver the way MotionService runs it: events from the system, the timed check for
 * a session that becomes long enough to count, and the rollover it hands to the service.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class ScreenLiveTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = sat.plusDays(1)
    private var now = 0L

    @Before fun setUp() {
        env = DayTestEnv()
        DayStore.get(env.ctx).replaceDays(listOf(DayBounds(sat, at(sat, 7), null, DaySignal.STEPS)))
        AppPreferences.date = sat.toString()
        ScreenLog.clock = { now }
        for (h in 7..22) WallLog.add(at(sat, h, 30), 600)
        WallLog.flush(env.ctx)
        now = at(sat, 8)
        ScreenLog.start(env.ctx, Handler(Looper.getMainLooper()))
    }

    @After fun tearDown() {
        ScreenLog.stop(env.ctx)
        env.close()
    }

    private fun at(date: LocalDate, hour: Int, minute: Int = 0, second: Int = 0) =
        DayRule.at(date, hour, zone) + minute * 60_000L + second * 1_000L

    private fun screen(action: String, ms: Long) {
        now = ms
        env.ctx.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Lets [ms] pass on the clock and on the service thread's timers. */
    private fun waitUntil(ms: Long) {
        val step = ms - now
        now = ms
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
    }

    private fun nextForcedUpdate(): Intent? {
        val app = shadowOf(env.ctx)
        while (true) {
            val intent = app.nextStartedService ?: return null
            if (intent.hasExtra("FORCE_UPDATE")) return intent
        }
    }

    @Test fun unlockOnADeskMorningRollsOverOnceTheSessionCounts() {
        screen(Intent.ACTION_SCREEN_OFF, at(sat, 23, 30))
        // A look at the clock at 06:00 doesn't wake.
        screen(Intent.ACTION_SCREEN_ON, at(sun, 6))
        waitUntil(at(sun, 6, 1))
        screen(Intent.ACTION_SCREEN_OFF, at(sun, 6, 1))
        waitUntil(at(sun, 6, 10))
        assertNull(nextForcedUpdate())
        assertEquals(sat.toString(), DayClock.label(now))

        screen(Intent.ACTION_SCREEN_ON, at(sun, 9, 10))
        screen(Intent.ACTION_USER_PRESENT, at(sun, 9, 10, 3))
        assertNull(nextForcedUpdate())
        assertEquals(at(sun, 9, 15), DayClock.nextChangeMs(at(sun, 9, 12), zone))

        // The timed check fires once the session lasts five minutes, with no screen event or step.
        waitUntil(at(sun, 9, 15, 1))
        assertTrue(nextForcedUpdate() != null)
        assertEquals(sun.toString(), DayClock.label(now))

        // What the service does with the forced update.
        DayHistory.onRollover(env.ctx, sat.toString(), sun.toString(), now = now)
        val store = DayStore.get(env.ctx)
        assertEquals(DayBounds(sat, at(sat, 7), at(sun, 9), DaySignal.STEPS), store.day(sat))
        assertEquals(DayBounds(sun, at(sun, 9), null, DaySignal.SCREEN), store.openDay())
    }

    @Test fun screenTurnedOffBeforeItCountsCancelsTheCheck() {
        screen(Intent.ACTION_SCREEN_OFF, at(sat, 23, 30))
        screen(Intent.ACTION_SCREEN_ON, at(sun, 9, 10))
        screen(Intent.ACTION_SCREEN_OFF, at(sun, 9, 12))
        waitUntil(at(sun, 9, 30))
        assertNull(nextForcedUpdate())
        assertEquals(sat.toString(), DayClock.label(now))
    }

    @Test fun recordsEveryEventWithTheRecordingMarkers() {
        screen(Intent.ACTION_SCREEN_OFF, at(sat, 23, 30))
        screen(Intent.ACTION_SCREEN_ON, at(sun, 9, 10))
        screen(Intent.ACTION_USER_PRESENT, at(sun, 9, 10, 3))
        now = at(sun, 9, 20)
        ScreenLog.stop(env.ctx)
        assertEquals(
            listOf(
                ScreenTimeline.START, ScreenTimeline.ON, ScreenTimeline.OFF,
                ScreenTimeline.ON, ScreenTimeline.UNLOCK, ScreenTimeline.STOP,
            ),
            DayStore.get(env.ctx).screenEvents().map { it.type },
        )
    }
}
