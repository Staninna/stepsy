package com.nvllz.stepsy.fork.records

import android.content.Context
import com.nvllz.stepsy.fork.data.RecordStats
import com.nvllz.stepsy.fork.data.Records
import com.nvllz.stepsy.fork.trends.StatsPrefs
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import java.time.LocalDate

/** What the Records screen draws; [records] null means nothing was ever logged. */
data class RecordsState(val prefs: StatsPrefs, val today: LocalDate, val records: Records?) {
    val km: Double get() = records?.let { RecordStats.km(it.totalSteps, prefs.stepLengthCm) } ?: 0.0
}

internal object RecordsLoader {
    /** Reads the whole history and the hourly slots and computes the records. Blocking. */
    fun load(ctx: Context): RecordsState {
        val db = Database.getInstance(ctx.applicationContext)
        val prefs = StatsPrefs.load(ctx)
        val today = LocalDate.parse(Util.todayDateString())
        val first = db.firstEntry
        val last = db.lastEntry
        if (first.isNullOrEmpty() || last.isNullOrEmpty()) return RecordsState(prefs, today, null)

        val days = db.getEntries(first, maxOf(last, today.toString())).mapNotNull { e -> parse(e.date)?.let { it to e.steps } }.toMutableList()
        if (AppPreferences.date == today.toString()) days += today to AppPreferences.steps
        val hourly = db.loadSlotsRange(first, today.toString()).mapNotNull { s -> parse(s.date)?.let { it to s.slots } }
        return RecordsState(prefs, today, RecordStats.compute(days, hourly, prefs.goals, prefs.firstDow, today))
    }

    /** Parses an ISO date, mapping non-ASCII digits first, as upstream's achievements do. */
    private fun parse(raw: String): LocalDate? = runCatching {
        LocalDate.parse(buildString(raw.length) { for (c in raw.trim()) Character.digit(c, 10).let { append(if (it >= 0) '0' + it else c) } })
    }.getOrNull()
}
