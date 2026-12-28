package com.nvllz.stepsy.fork.nudge

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.datastore.preferences.core.edit
import com.nvllz.stepsy.fork.day.DayBounds
import com.nvllz.stepsy.fork.day.DayClock
import com.nvllz.stepsy.fork.day.DayRule
import com.nvllz.stepsy.fork.day.DayStore
import com.nvllz.stepsy.fork.day.DayTestEnv
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, instrumentedPackages = ["com.nvllz.stepsy"])
class EveningNudgeTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val mon = LocalDate.of(2026, 12, 7)
    private val tue = mon.plusDays(1)

    @Before fun setUp() {
        env = DayTestEnv()
        shadowOf(env.ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        env.clock(mon, 19)
        DayStore.get(env.ctx).replaceDays(listOf(DayBounds(mon, DayRule.at(mon, 7, zone), null)))
        DayClock.forgetOpenDay()
        counted(mon, 3_000)
        AppPreferences.dailyGoalTarget = 8_000
    }

    @After fun tearDown() = env.close()

    private fun counted(day: LocalDate, steps: Int) {
        AppPreferences.date = day.toString()
        AppPreferences.steps = steps
    }

    /** Past Mondays that took [evening] more steps at nine in the evening. */
    private fun usualEvening(evening: Int) {
        for (week in 1L..4L) {
            val slots = IntArray(Database.SLOT_COUNT)
            slots[10] = 3_000
            slots[21] = evening
            env.db.addEntry(mon.minusWeeks(week).toString(), slots.sum())
            env.db.saveSlots(mon.minusWeeks(week).toString(), slots, (1L shl 10) or (1L shl 21))
        }
    }

    private fun sent(): Notification? =
        shadowOf(env.ctx.getSystemService(NotificationManager::class.java)).getNotification(EveningNudge.NOTIFICATION_ID)

    private fun clearSent() = env.ctx.getSystemService(NotificationManager::class.java).cancelAll()

    private fun nudged(): Boolean {
        EveningNudge.onAlarm(env.ctx)
        return (sent() != null).also { clearSent() }
    }

    @Test fun aQuietDayGetsTheMessage() {
        EveningNudge.onAlarm(env.ctx)
        val extras = sent()!!.extras
        assertEquals("5,000 steps left today", extras.getString(Notification.EXTRA_TITLE))
        assertEquals("About 50 minutes of walking gets you to your goal", extras.getString(Notification.EXTRA_TEXT))
    }

    @Test fun aDayThatUsuallyGetsThereStaysQuiet() {
        usualEvening(6_000)
        assertEquals(false, nudged())
    }

    @Test fun aDayThatUsuallyEndsShortGetsTheMessage() {
        usualEvening(2_000)
        assertEquals(true, nudged())
    }

    @Test fun aGoalReachedStaysQuiet() {
        counted(mon, 8_000)
        assertEquals(false, nudged())
    }

    @Test fun noGoalStaysQuiet() {
        AppPreferences.dailyGoalTarget = 0
        assertEquals(false, nudged())
    }

    @Test fun aPauseStaysQuiet() {
        AppPreferences.isPaused = true
        assertEquals(false, nudged())
        AppPreferences.isPaused = false
        assertEquals(true, nudged()) // the quiet one didn't use up the day
    }

    @Test fun switchedOffStaysQuiet() {
        AppPreferences.encouragingNotifications = false
        assertEquals(false, nudged())
        assertNull(alarm())
    }

    @Test fun aCountFromAnotherDayStaysQuiet() {
        counted(mon.minusDays(1), 200)
        assertEquals(false, nudged())
    }

    @Test fun onceADay() {
        assertEquals(true, nudged())
        assertEquals(false, nudged())
        // A later time chosen on the same day.
        runBlocking { EveningNudge.setMinute(env.ctx, 21 * 60) }
        env.clock(mon, 21)
        assertEquals(false, nudged())
    }

    @Test fun againTheNextDay() {
        assertEquals(true, nudged())
        env.clock(tue, 19)
        DayStore.get(env.ctx).replaceDays(listOf(DayBounds(mon, DayRule.at(mon, 7, zone), DayRule.at(tue, 7, zone)), DayBounds(tue, DayRule.at(tue, 7, zone), null)))
        DayClock.forgetOpenDay()
        counted(tue, 1_000)
        assertEquals(true, nudged())
    }

    @Test fun anAlarmHoursLateStaysQuiet() {
        env.clock(mon, 23)
        assertEquals(false, nudged())
    }

    private fun alarm(): Long? = shadowOf(env.ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms.singleOrNull()?.triggerAtTime

    @Test fun oneAlarmAtTheChosenTime() {
        env.clock(tue, 12)
        EveningNudge.schedule(env.ctx)
        assertEquals(DayRule.at(tue, 19, zone), alarm())
        runBlocking { EveningNudge.setMinute(env.ctx, 20 * 60 + 30) }
        assertEquals(DayRule.at(tue, 20, zone) + 30 * 60_000L, alarm())
        EveningNudge.schedule(env.ctx)
        assertEquals(DayRule.at(tue, 20, zone) + 30 * 60_000L, alarm())
    }

    @Test fun theNextAlarmFollowsTheZoneAndSummerTime() {
        val evening = ZonedDateTime.of(2026, 3, 28, 19, 0, 0, 0, zone) // the clock goes ahead that night
        assertEquals(
            evening.plusDays(1).toInstant().toEpochMilli(),
            EveningNudge.next(evening.toInstant().toEpochMilli(), 19 * 60, zone),
        )
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(
            ZonedDateTime.of(2026, 3, 29, 19, 0, 0, 0, tokyo).toInstant().toEpochMilli(),
            EveningNudge.next(evening.toInstant().toEpochMilli(), 19 * 60, tokyo),
        )
    }

    @Test fun theChosenTimeGoesAlongInAnExport() = runBlocking {
        EveningNudge.setMinute(env.ctx, 20 * 60)
        AppPreferences.dataStore.edit { prefs ->
            val key = prefs.asMap().keys.single { it.name == "fork_nudge_minute" }
            assertEquals(false, key.name in AppPreferences.EXPORT_EXCLUDED_KEYS)
        }
        Unit
    }
}
