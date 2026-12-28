package com.nvllz.stepsy.fork.day

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import java.time.LocalDate

/**
 * The fork's own database (`fork_day.db`, part of every device backup): steps per wall-clock
 * hour, where each logical day starts and ends and what started it, screen events
 * ([ScreenTimeline] types) and the daily goal over time. Upstream's database keys hourly slots by date and hour of day, which
 * can't hold a day longer than 24 hours or one that runs past midnight.
 */
internal class DayStore private constructor(context: Context) :
    SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE hours (hour_start_ms INTEGER PRIMARY KEY, steps INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE days (date TEXT PRIMARY KEY, start_ms INTEGER NOT NULL, end_ms INTEGER, start_by TEXT)")
        db.execSQL("CREATE INDEX days_start ON days(start_ms)")
        createScreen(db)
        createGoals(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE days ADD COLUMN start_by TEXT")
            createScreen(db)
        }
        if (oldVersion < 3) createGoals(db)
    }

    private fun createGoals(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE goals (from_date TEXT PRIMARY KEY, goal INTEGER NOT NULL)")
    }

    /** Each daily goal by the date it started; empty until [GoalHistory] writes the first. */
    fun goals(): Map<LocalDate, Int> {
        val out = HashMap<LocalDate, Int>()
        readableDatabase.rawQuery("SELECT from_date, goal FROM goals", null).use { c ->
            while (c.moveToNext()) {
                val from = runCatching { LocalDate.parse(c.getString(0)) }.getOrNull() ?: continue
                out[from] = c.getInt(1)
            }
        }
        return out
    }

    fun replaceGoals(goals: Map<LocalDate, Int>) {
        writableDatabase.transaction {
            delete("goals", null, null)
            for ((from, goal) in goals) {
                insert("goals", null, ContentValues().apply {
                    put("from_date", from.toString())
                    put("goal", goal)
                })
            }
        }
    }

    private fun createScreen(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE screen (id INTEGER PRIMARY KEY AUTOINCREMENT, ts_ms INTEGER NOT NULL, type INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX screen_ts ON screen(ts_ms)")
    }

    fun addScreen(ms: Long, type: Int) {
        writableDatabase.insert("screen", null, ContentValues().apply {
            put("ts_ms", ms)
            put("type", type)
        })
    }

    /**
     * Screen events from [fromMs] on, in recording order, led by the recording marker and the
     * screen state in force at [fromMs], both moved to [fromMs]. Those two say whether the
     * receiver was registered then and whether the screen was on.
     */
    fun screenEvents(fromMs: Long = Long.MIN_VALUE): List<ScreenEvent> {
        val out = ArrayList<ScreenEvent>()
        val db = readableDatabase
        if (fromMs != Long.MIN_VALUE) {
            val marker = latestBefore(db, fromMs, MARKERS)
            if (marker == ScreenTimeline.START) {
                out.add(ScreenEvent(fromMs, marker))
                latestBefore(db, fromMs, STATES)?.let { out.add(ScreenEvent(fromMs, it)) }
            }
        }
        db.rawQuery("SELECT ts_ms, type FROM screen WHERE ts_ms >= ? ORDER BY ts_ms, id", arrayOf(fromMs.toString()))
            .use { c -> while (c.moveToNext()) out.add(ScreenEvent(c.getLong(0), c.getInt(1))) }
        return out
    }

    /**
     * Drops screen events before [beforeMs]. The recording marker and screen state in force then
     * stay, moved to [beforeMs], so a span still running keeps its start without the nights
     * whose events are gone.
     */
    fun pruneScreen(beforeMs: Long) {
        writableDatabase.transaction {
            val keep = listOfNotNull(latestIdBefore(this, beforeMs, MARKERS), latestIdBefore(this, beforeMs, STATES))
            val kept = if (keep.isEmpty()) "" else " AND id NOT IN (${keep.joinToString()})"
            delete("screen", "ts_ms < ?$kept", arrayOf(beforeMs.toString()))
            for (id in keep) execSQL("UPDATE screen SET ts_ms = ? WHERE id = ?", arrayOf<Any>(beforeMs, id))
        }
    }

    private fun latestBefore(db: SQLiteDatabase, ms: Long, types: String): Int? =
        db.rawQuery("SELECT type FROM screen WHERE ts_ms < ? AND type IN ($types) ORDER BY ts_ms DESC, id DESC LIMIT 1", arrayOf(ms.toString()))
            .use { c -> if (c.moveToFirst()) c.getInt(0) else null }

    private fun latestIdBefore(db: SQLiteDatabase, ms: Long, types: String): Long? =
        db.rawQuery("SELECT id FROM screen WHERE ts_ms < ? AND type IN ($types) ORDER BY ts_ms DESC, id DESC LIMIT 1", arrayOf(ms.toString()))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    /** Adds [steps] onto the stored hours. */
    fun addHours(steps: Map<Long, Int>) {
        if (steps.isEmpty()) return
        writableDatabase.transaction {
            for ((hour, delta) in steps) {
                if (delta == 0) continue
                compileStatement("UPDATE hours SET steps = steps + ? WHERE hour_start_ms = ?").use {
                    it.bindLong(1, delta.toLong())
                    it.bindLong(2, hour)
                    if (it.executeUpdateDelete() == 0) {
                        insert("hours", null, ContentValues().apply {
                            put("hour_start_ms", hour)
                            put("steps", delta)
                        })
                    }
                }
            }
        }
    }

    fun replaceHours(hours: Map<Long, Int>) {
        writableDatabase.transaction {
            delete("hours", null, null)
            for ((hour, steps) in hours) {
                if (steps <= 0) continue
                insert("hours", null, ContentValues().apply {
                    put("hour_start_ms", hour)
                    put("steps", steps)
                })
            }
        }
    }

    /** Hours from [fromMs] on (inclusive) up to [toMs] (exclusive). */
    fun hours(fromMs: Long = Long.MIN_VALUE, toMs: Long = Long.MAX_VALUE): Map<Long, Int> {
        val out = HashMap<Long, Int>()
        readableDatabase.rawQuery(
            "SELECT hour_start_ms, steps FROM hours WHERE hour_start_ms >= ? AND hour_start_ms < ?",
            arrayOf(fromMs.toString(), toMs.toString()),
        ).use { c -> while (c.moveToNext()) out[c.getLong(0)] = c.getInt(1) }
        return out
    }

    fun clearHours() {
        writableDatabase.delete("hours", null, null)
    }

    /** The open day: the latest one, normally without an end. */
    fun openDay(): DayBounds? = queryDays("SELECT $DAY_COLUMNS FROM days ORDER BY start_ms DESC LIMIT 1").firstOrNull()

    fun day(label: LocalDate): DayBounds? =
        queryDays("SELECT $DAY_COLUMNS FROM days WHERE date = ?", label.toString()).firstOrNull()

    fun dayAt(ms: Long): DayBounds? =
        queryDays("SELECT $DAY_COLUMNS FROM days WHERE start_ms <= ? ORDER BY start_ms DESC LIMIT 1", ms.toString())
            .firstOrNull()?.takeIf { ms in it }

    fun days(from: LocalDate, to: LocalDate): List<DayBounds> =
        queryDays("SELECT $DAY_COLUMNS FROM days WHERE date >= ? AND date <= ? ORDER BY start_ms", from.toString(), to.toString())

    /** Replaces every day with [days]. */
    fun replaceDays(days: List<DayBounds>) {
        writableDatabase.transaction {
            delete("days", null, null)
            for (day in days) insertDay(this, day)
        }
    }

    /** Writes [days], replacing stored days with the same date and any stored day that starts at or after the first of them. */
    fun saveDays(days: List<DayBounds>) {
        if (days.isEmpty()) return
        writableDatabase.transaction {
            delete("days", "start_ms >= ?", arrayOf(days.first().startMs.toString()))
            for (day in days) {
                delete("days", "date = ?", arrayOf(day.label.toString()))
                insertDay(this, day)
            }
        }
    }

    private fun insertDay(db: SQLiteDatabase, day: DayBounds) {
        db.insert("days", null, ContentValues().apply {
            put("date", day.label.toString())
            put("start_ms", day.startMs)
            if (day.endMs != null) put("end_ms", day.endMs) else putNull("end_ms")
            if (day.startBy != null) put("start_by", day.startBy.key) else putNull("start_by")
        })
    }

    private fun queryDays(sql: String, vararg args: String): List<DayBounds> {
        val out = ArrayList<DayBounds>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { LocalDate.parse(c.getString(0)) }.getOrNull() ?: continue
                out.add(DayBounds(label, c.getLong(1), if (c.isNull(2)) null else c.getLong(2), DaySignal.of(c.getString(3))))
            }
        }
        return out
    }

    companion object {
        private const val NAME = "fork_day.db"
        private const val VERSION = 3
        private const val DAY_COLUMNS = "date, start_ms, end_ms, start_by"
        private const val MARKERS = "${ScreenTimeline.START}, ${ScreenTimeline.STOP}"
        private const val STATES = "${ScreenTimeline.OFF}, ${ScreenTimeline.ON}, ${ScreenTimeline.UNLOCK}"

        @Volatile private var instance: DayStore? = null

        fun get(context: Context): DayStore = instance ?: synchronized(this) {
            instance ?: DayStore(context.applicationContext).also { instance = it }
        }

        /** Closes and forgets the shared instance; tests use it to start from a fresh file. */
        internal fun reset() = synchronized(this) {
            instance?.close()
            instance = null
        }
    }
}
