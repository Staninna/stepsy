package com.nvllz.stepsy.fork.day

import android.app.Application
import androidx.datastore.preferences.core.edit
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/** A fresh app context, upstream database, fork day store and Amsterdam clock for one test. */
internal class DayTestEnv(dayStartHour: Int = 0) {
    val ctx: Application = RuntimeEnvironment.getApplication()
    private val zoneBefore: TimeZone = TimeZone.getDefault()

    init {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Amsterdam"))
        dropSingletons()
        AppPreferences.init(ctx)
        runBlocking {
            AppPreferences.dataStore.edit {
                it.clear() // one DataStore serves the whole test process
                it[AppPreferences.PreferenceKeys.HOURLY_BREAKDOWN] = true
                it[AppPreferences.PreferenceKeys.DAY_START_HOUR] = dayStartHour
            }
        }
        Util.init(ctx)
        Util.refreshDayStartCache()
        DayClock.init(ctx)
    }

    val db: Database get() = Database.getInstance(ctx)

    /**
     * The app's clock and a way to set it, for tests that instrument the app's package. A test
     * class itself is never instrumented, so its own System.currentTimeMillis() is the real clock.
     */
    val now: Long get() = System.currentTimeMillis()

    fun clock(date: LocalDate, hour: Int, minute: Int = 0) =
        ShadowSystemClock.advanceBy(Duration.ofMillis(DayRule.at(date, hour, ZoneId.of("Europe/Amsterdam")) + minute * 60_000L - now))

    fun close() {
        dropSingletons()
        TimeZone.setDefault(zoneBefore)
    }

    private fun dropSingletons() {
        Database::class.java.getDeclaredField("instance").apply { isAccessible = true }.let { field ->
            (field.get(null) as? Database)?.close()
            field.set(null, null)
        }
        DayStore.reset()
        DayClock.resetForTest()
        ScreenLog.resetForTest()
        WallLog.dropPending()
        WallLog.reset()
    }
}
