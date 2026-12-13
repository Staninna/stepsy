package com.nvllz.stepsy.fork.day

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** fork_day.db: the upgrade from the first schema, and screen event storage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class DayStoreTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = sat.plusDays(1)

    @Before fun setUp() {
        env = DayTestEnv()
        DayStore.reset()
        env.ctx.deleteDatabase("fork_day.db")
    }

    @After fun tearDown() = env.close()

    private fun at(date: LocalDate, hour: Int) = DayRule.at(date, hour, zone)

    @Test fun upgradeFromVersionOneKeepsHoursAndDays() {
        val file = env.ctx.getDatabasePath("fork_day.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE hours (hour_start_ms INTEGER PRIMARY KEY, steps INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE days (date TEXT PRIMARY KEY, start_ms INTEGER NOT NULL, end_ms INTEGER)")
            db.execSQL("CREATE INDEX days_start ON days(start_ms)")
            db.insert("hours", null, ContentValues().apply { put("hour_start_ms", at(sat, 9)); put("steps", 812) })
            db.insert("hours", null, ContentValues().apply { put("hour_start_ms", at(sun, 13)); put("steps", 140) })
            db.insert("days", null, ContentValues().apply { put("date", sat.toString()); put("start_ms", at(sat, 7)); put("end_ms", at(sun, 13)) })
            db.insert("days", null, ContentValues().apply { put("date", sun.toString()); put("start_ms", at(sun, 13)); putNull("end_ms") })
            db.version = 1
        }

        val store = DayStore.get(env.ctx)
        assertEquals(mapOf(at(sat, 9) to 812, at(sun, 13) to 140), store.hours())
        assertEquals(DayBounds(sat, at(sat, 7), at(sun, 13)), store.day(sat))
        assertEquals(DayBounds(sun, at(sun, 13), null), store.openDay())
        assertEquals(2, store.readableDatabase.version)

        // The new column and table work on the upgraded file.
        store.saveDays(listOf(DayBounds(sun, at(sun, 13), at(sun.plusDays(1), 9), DaySignal.STEPS), DayBounds(sun.plusDays(1), at(sun.plusDays(1), 9), null, DaySignal.SCREEN)))
        assertEquals(DaySignal.SCREEN, store.openDay()?.startBy)
        assertEquals(DaySignal.STEPS, store.day(sun)?.startBy)
        store.addScreen(at(sun, 20), ScreenTimeline.START)
        assertEquals(listOf(ScreenEvent(at(sun, 20), ScreenTimeline.START)), store.screenEvents())
    }

    @Test fun screenEventsFromATimeStartWithTheStateInForce() {
        val store = DayStore.get(env.ctx)
        store.addScreen(at(sat, 8), ScreenTimeline.START)
        store.addScreen(at(sat, 8), ScreenTimeline.OFF)
        store.addScreen(at(sat, 22), ScreenTimeline.ON)
        store.addScreen(at(sun, 1), ScreenTimeline.OFF)
        store.addScreen(at(sun, 9), ScreenTimeline.ON)
        assertEquals(
            listOf(
                ScreenEvent(at(sat, 23), ScreenTimeline.START),
                ScreenEvent(at(sat, 23), ScreenTimeline.ON),
                ScreenEvent(at(sun, 1), ScreenTimeline.OFF),
                ScreenEvent(at(sun, 9), ScreenTimeline.ON),
            ),
            store.screenEvents(at(sat, 23)),
        )
        // After a stop, nothing was recording.
        store.addScreen(at(sun, 10), ScreenTimeline.STOP)
        assertEquals(emptyList<ScreenEvent>(), store.screenEvents(at(sun, 11)))
    }

    @Test fun pruneKeepsARunningSpanWithoutItsOldNights() {
        val store = DayStore.get(env.ctx)
        store.addScreen(at(sat, 8), ScreenTimeline.START)
        store.addScreen(at(sat, 8), ScreenTimeline.ON)
        store.addScreen(at(sat, 9), ScreenTimeline.OFF)
        store.addScreen(at(sat, 22), ScreenTimeline.ON)
        store.addScreen(at(sun, 9), ScreenTimeline.UNLOCK)
        store.pruneScreen(at(sun, 0))
        assertEquals(
            listOf(
                ScreenEvent(at(sun, 0), ScreenTimeline.START),
                ScreenEvent(at(sun, 0), ScreenTimeline.ON),
                ScreenEvent(at(sun, 9), ScreenTimeline.UNLOCK),
            ),
            store.screenEvents(),
        )
        val timeline = ScreenTimeline.of(store.screenEvents(), live = true)
        assertEquals(listOf(ScreenSpan(at(sun, 0), null)), timeline.spans)
    }
}
