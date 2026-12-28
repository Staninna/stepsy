package com.nvllz.stepsy.fork.count

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import com.nvllz.stepsy.fork.day.DayBounds
import com.nvllz.stepsy.fork.day.DayClock
import com.nvllz.stepsy.fork.day.DayHistory
import com.nvllz.stepsy.fork.day.DayRule
import com.nvllz.stepsy.fork.day.DayStore
import com.nvllz.stepsy.fork.day.DayTestEnv
import com.nvllz.stepsy.service.MidnightResetReceiver
import com.nvllz.stepsy.service.MotionService
import com.nvllz.stepsy.util.AppPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * The real MotionService on a fake step sensor. Every test walks a known number of steps and
 * compares the exact total the app ends up with. Stopping a service and starting a new one is what
 * a killed process looks like: MotionService saves nothing when it goes. Instrumenting the app's
 * own package puts its System.currentTimeMillis() on the test's clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, instrumentedPackages = ["com.nvllz.stepsy"])
class StepCountTest {
    private lateinit var env: DayTestEnv
    private lateinit var sensor: Sensor
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val mon = LocalDate.of(2026, 12, 7)
    private val tue = mon.plusDays(1)

    /** What the phone's step counter says: steps since the last boot. */
    private var counter = 40_000
    private var service: ServiceController<MotionService>? = null

    @Before fun setUp() {
        env = DayTestEnv()
        shadowOf(env.ctx).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        shadowOf(env.ctx.packageManager).setSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER, true)
        sensor = ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER)
        shadowOf(env.ctx.getSystemService(SensorManager::class.java)).addSensor(sensor)
        shadowOf(env.ctx.getSystemService(PowerManager::class.java)).turnScreenOn(false) // or nobody ever sleeps
        bootCount(3)
        clock(mon, 9)
        DayStore.get(env.ctx).replaceDays(listOf(DayBounds(mon, DayRule.at(mon, 7, zone), null)))
        DayClock.prefs(env.ctx).edit().putBoolean("history_resplit", true).commit()
        DayClock.forgetOpenDay()
        runBlocking { AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.ENCOURAGING_NOTIFICATIONS] = false } }
        start()
        reading() // the first reading only sets the start
    }

    @After fun tearDown() {
        kill()
        env.close()
    }

    private fun bootCount(n: Int) = Settings.Global.putInt(env.ctx.contentResolver, Settings.Global.BOOT_COUNT, n)

    private fun clock(date: LocalDate, hour: Int, minute: Int = 0) = env.clock(date, hour, minute)

    private fun later(minutes: Long) = ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))

    private fun start() {
        service = Robolectric.buildService(MotionService::class.java).create()
        settle()
    }

    private fun kill() {
        settle()
        service?.destroy()
        service = null
        shadowOf(Looper.getMainLooper()).idle()
    }

    private val looper: Looper
        get() = (MotionService::class.java.getDeclaredField("serviceThread").apply { isAccessible = true }.get(service!!.get()) as HandlerThread).looper

    /** Runs what waits on the service's own thread. */
    private fun settle() {
        if (service != null) shadowOf(looper).idle()
    }

    private fun send(intent: Intent) {
        service!!.get().onStartCommand(intent, 0, 1)
        settle()
    }

    /** The sensor reports its counter, on the service's thread like the real one. */
    private fun reading() {
        val event = SensorEventBuilder.newBuilder().setSensor(sensor).setValues(floatArrayOf(counter.toFloat()))
            .setTimestamp(SystemClock.elapsedRealtimeNanos()).build()
        Handler(looper).post { shadowOf(env.ctx.getSystemService(SensorManager::class.java)).sendSensorEventToListeners(event) }
        settle()
    }

    /** Walks [steps] with the sensor reporting every 50, a minute apart. */
    private fun walk(steps: Int) {
        var left = steps
        while (left > 0) {
            val n = minOf(50, left)
            counter += n
            left -= n
            later(1)
            reading()
        }
    }

    /** Steps the phone counts while nobody listens. */
    private fun walkUnseen(steps: Int) {
        counter += steps
    }

    private fun openApp() {
        send(Intent(env.ctx, MotionService::class.java).setAction(MotionService.ACTION_SUBSCRIBE))
        send(Intent(env.ctx, MotionService::class.java).putExtra("FORCE_UPDATE", true))
    }

    private fun edit(steps: Int) =
        send(Intent(env.ctx, MotionService::class.java).putExtra("MANUAL_STEP_COUNT_CHANGE", true).putExtra(MotionService.KEY_STEPS, steps))

    private fun pause() = send(Intent(env.ctx, MotionService::class.java).setAction(MotionService.ACTION_PAUSE_COUNTING))
    private fun resume() = send(Intent(env.ctx, MotionService::class.java).setAction(MotionService.ACTION_RESUME_COUNTING))

    /** Today's count, written out the way the service does half a minute after the last step. */
    private fun today(): Int {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(70))
        settle()
        return AppPreferences.steps
    }

    private fun stored(date: LocalDate) = env.db.getSumSteps(date.toString(), date.toString())

    @Test fun plainWalk() {
        walk(1_000)
        assertEquals(1_000, today())
        assertEquals(1_000, stored(mon))
    }

    @Test fun openingTheAppCostsNothing() {
        walk(500)
        repeat(5) {
            walkUnseen(37) // between the last reading and the visit
            openApp()
            walk(100)
        }
        assertEquals(500 + 5 * 137, today())
    }

    @Test fun editingTheCountKeepsWhatFollows() {
        walk(500)
        walkUnseen(30)
        edit(2_000)
        walk(200)
        assertEquals(2_230, today())
    }

    @Test fun editingDownKeepsWhatFollows() {
        walk(500)
        edit(100)
        walkUnseen(15)
        walk(50)
        assertEquals(165, today())
    }

    @Test fun aNewDayStartsWithoutLosingAStep() {
        walk(1_000)
        clock(tue, 8)
        walk(600)
        assertEquals(600, today())
        assertEquals("2026-12-08", AppPreferences.date)
        assertEquals(1_000, stored(mon))
        assertEquals(600, stored(tue))
    }

    @Test fun aNewDayWithTheFixedDayStart() {
        DayClock.setDynamicSetting(env.ctx, false)
        walk(1_000)
        clock(tue, 0, 30)
        walk(600)
        today()
        // The service sees the new day after the reading that crosses midnight, which stays with
        // the closing day unless the hourly log moves it over.
        assertEquals(1_600, stored(mon) + stored(tue))
        assertEquals(600, stored(tue))
    }

    @Test fun aNewDayWhileTheAppIsDead() {
        walk(1_000)
        today()
        kill()
        clock(tue, 8, 15)
        walkUnseen(700)
        start()
        reading()
        walk(100)
        assertEquals(800, today())
        assertEquals("2026-12-08", AppPreferences.date)
        assertEquals(1_000, stored(mon))
        assertEquals(800, stored(tue))
    }

    @Test fun aNewDayWhileTheAppIsDeadWithoutHours() {
        runBlocking { AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.HOURLY_BREAKDOWN] = false } }
        DayClock.refresh()
        send(Intent(env.ctx, MotionService::class.java).setAction("UPDATE_NOTIFICATION"))
        walk(1_000)
        today()
        kill()
        clock(tue, 8, 15)
        walkUnseen(700)
        start()
        reading()
        assertEquals(700, today())
        assertEquals(1_000, stored(mon))
        assertEquals(700, stored(tue))
    }

    @Test fun anAppUpdatePicksUpWhereItLeft() {
        walk(1_000)
        // Killed in the middle of a walk, before the last readings were saved.
        kill()
        walkUnseen(320)
        start()
        reading()
        assertEquals(1_320, today())
        walk(100)
        assertEquals(1_420, today())
    }

    @Test fun openingTheAppAfterAnUpdateBeforeTheFirstReading() {
        walk(1_000)
        kill()
        walkUnseen(320)
        start()
        openApp()
        reading()
        assertEquals(1_320, today())
    }

    @Test fun manyRestartsAddUp() {
        repeat(8) {
            walk(130)
            kill()
            walkUnseen(20)
            start()
        }
        reading()
        assertEquals(8 * 150, today())
    }

    @Test fun aRebootStartsTheSensorAtZero() {
        walk(1_000)
        today()
        kill()
        bootCount(4)
        counter = 0
        start()
        reading()
        walk(400)
        assertEquals(1_400, today())
    }

    @Test fun aRebootNeverCountsTheOldReading() {
        counter = 100
        kill()
        start()
        reading()
        walk(200)
        today()
        kill()
        // The new boot has already passed the old reading when the app starts.
        bootCount(4)
        counter = 5_000
        start()
        reading()
        walk(50)
        assertEquals(250, today())
    }

    @Test fun aPauseDoesNotCount() {
        walk(1_000)
        pause()
        walk(300)
        openApp()
        walk(200)
        resume()
        walk(150)
        assertEquals(1_150, today())
    }

    @Test fun aPauseSurvivesARestart() {
        walk(1_000)
        pause()
        walk(100)
        kill()
        walkUnseen(500)
        start()
        reading()
        assertEquals(1_000, today())
        resume()
        walk(150)
        assertEquals(1_150, today())
    }

    @Test fun aTimedPauseThatEndsWhileTheAppIsDead() {
        walk(1_000)
        send(
            Intent(env.ctx, MotionService::class.java).setAction(MotionService.ACTION_PAUSE_COUNTING)
                .putExtra("TIMED_PAUSE", true).putExtra("DURATION_MINUTES", 30)
                .putExtra("END_TIME", env.now + 30 * 60_000L),
        )
        walk(100)
        kill()
        walkUnseen(900)
        later(60)
        start()
        reading()
        walk(150)
        assertEquals(1_150, today())
    }

    @Test fun aClockChangeKeepsTheCount() {
        walk(1_000)
        clock(mon, 20)
        openApp()
        walk(250)
        assertEquals(1_250, today())
    }

    @Test fun aTimeZoneChangeKeepsTheTotal() {
        walk(1_000)
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        walkUnseen(40)
        openApp()
        walk(250)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Amsterdam"))
        openApp()
        walk(100)
        today()
        assertEquals(1_390, env.db.getSumSteps("2000-01-01", "9999-12-31"))
    }

    @Test fun aRestoreOntoAnotherPhoneGainsNothing() {
        walk(1_000)
        today()
        kill()
        // Seedvault leaves noBackupFilesDir behind; the new phone has its own sensor and boots.
        env.ctx.noBackupFilesDir.deleteRecursively()
        counter = 900_000
        start()
        reading()
        assertEquals(1_000, today())
        walk(120)
        assertEquals(1_120, today())
    }

    @Test fun theReadingStaysOutOfTheBackup() {
        walk(1_000)
        assertTrue(File(env.ctx.noBackupFilesDir, "fork_step_reading").exists())
    }

    @Test fun anImportReplacesTheCountOnly() {
        walk(1_000)
        runBlocking { AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.STEPS] = 4_000 } }
        send(
            Intent(env.ctx, MotionService::class.java).putExtra("FORCE_UPDATE", true)
                .putExtra(MotionService.KEY_STEPS, 4_000).putExtra(MotionService.KEY_DATE, mon.toString()),
        )
        walk(100)
        assertEquals(4_100, today())
    }

    @Test fun theClockReceiverIsRegisteredForTheRealBroadcast() {
        for (action in listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val found = env.ctx.packageManager.queryBroadcastReceivers(Intent(action).setPackage(env.ctx.packageName), 0)
            assertTrue(action, found.any { it.activityInfo.name == MidnightResetReceiver::class.java.name })
        }
    }
}
