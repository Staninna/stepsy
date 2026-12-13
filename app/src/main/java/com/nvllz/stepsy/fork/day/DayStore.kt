package com.nvllz.stepsy.fork.day

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import java.time.LocalDate

/**
 * The fork's own database (`fork_day.db`, part of every device backup): steps per wall-clock
 * hour, and where each logical day starts and ends. Upstream's database keys hourly slots by date
 * and hour of day, which can't hold a day longer than 24 hours or one that runs past midnight.
 */
internal class DayStore private constructor(context: Context) :
    SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE hours (hour_start_ms INTEGER PRIMARY KEY, steps INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE days (date TEXT PRIMARY KEY, start_ms INTEGER NOT NULL, end_ms INTEGER)")
        db.execSQL("CREATE INDEX days_start ON days(start_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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
    fun openDay(): DayBounds? = queryDays("SELECT date, start_ms, end_ms FROM days ORDER BY start_ms DESC LIMIT 1").firstOrNull()

    fun day(label: LocalDate): DayBounds? =
        queryDays("SELECT date, start_ms, end_ms FROM days WHERE date = ?", label.toString()).firstOrNull()

    fun dayAt(ms: Long): DayBounds? =
        queryDays("SELECT date, start_ms, end_ms FROM days WHERE start_ms <= ? ORDER BY start_ms DESC LIMIT 1", ms.toString())
            .firstOrNull()?.takeIf { ms in it }

    fun days(from: LocalDate, to: LocalDate): List<DayBounds> =
        queryDays("SELECT date, start_ms, end_ms FROM days WHERE date >= ? AND date <= ? ORDER BY start_ms", from.toString(), to.toString())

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
        })
    }

    private fun queryDays(sql: String, vararg args: String): List<DayBounds> {
        val out = ArrayList<DayBounds>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { LocalDate.parse(c.getString(0)) }.getOrNull() ?: continue
                out.add(DayBounds(label, c.getLong(1), if (c.isNull(2)) null else c.getLong(2)))
            }
        }
        return out
    }

    companion object {
        private const val NAME = "fork_day.db"
        private const val VERSION = 1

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
