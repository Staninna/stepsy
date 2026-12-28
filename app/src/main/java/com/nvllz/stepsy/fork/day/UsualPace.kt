package com.nvllz.stepsy.fork.day

import android.content.Context
import com.nvllz.stepsy.fork.data.TodayStats
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import java.time.LocalDate
import java.time.ZoneId

/**
 * Today and the same weekday of the last weeks, hour by hour from the same moment of the morning.
 * All slots come from [TodayStats.align], so they compare whatever hour each day started at.
 */
internal class Pace(
    /** When slot 0 of today starts. */
    val anchorMs: Long,
    /** Minutes from the anchor to now. */
    val minute: Int,
    val today: IntArray,
    /** Each usual day by date, [TodayStats.usualDays] picks from it. */
    val history: Map<LocalDate, IntArray>,
    private val date: LocalDate,
) {
    val usual: List<IntArray> get() = TodayStats.usualDays(history, date)

    fun compared(): TodayStats.Usual? = TodayStats.comparedToUsual(today, history, date, minute)

    /** The usual running total along a chart of [hours] hours whose first hour starts at [startMs]. */
    fun curve(startMs: Long, hours: Int): TodayStats.UsualCurve? =
        TodayStats.usualCurve(usual, ((startMs - anchorMs) / 60_000L).toInt(), hours)

    /** When [steps] now become [goal] on a usual day, as a moment in time. */
    fun goalEta(steps: Int, goal: Int, nowMs: Long): Long? =
        TodayStats.goalEta(steps, usual, minute, goal)?.let { nowMs + (it - minute) * 60_000L }
}

internal object UsualPace {
    /**
     * Reads the days to compare. They line up from [DayRule.WAKE_FROM_HOUR], the earliest a
     * sleep-based day can start, or from the fixed start hour when that rule is on. Lining them up
     * from the hour today started would leave out what a usual day has by then. Blocking.
     */
    fun load(context: Context, today: LocalDate, nowMs: Long = System.currentTimeMillis()): Pace? =
        load(context, today, live = true, nowMs)

    /** The usual days for a chart of the past [day], without the day's own steps. Blocking. */
    fun loadPast(context: Context, day: LocalDate): Pace? = load(context, day, live = false, System.currentTimeMillis())

    private fun load(context: Context, today: LocalDate, live: Boolean, nowMs: Long): Pace? {
        if (!DayClock.ready) return null
        val zone = ZoneId.systemDefault()
        val sleepBased = DayClock.active()
        val startHour = AppPreferences.dayStartHour
        fun anchor(date: LocalDate) =
            if (sleepBased) DayRule.at(date, DayRule.WAKE_FROM_HOUR, zone) else DayRule.fixedStart(date, startHour, zone)

        val store = DayStore.get(context)
        val db = Database.getInstance(context)
        val slotStart = if (sleepBased) DayRule.WAKE_FROM_HOUR else startHour

        /** The day by its own bounds, or by upstream's slots for days the wall log doesn't have. */
        fun slots(date: LocalDate): IntArray? {
            val bounds = store.day(date)
            val hours = if (bounds == null) emptyMap() else store.hours(DayRule.hourStart(bounds.startMs, zone), bounds.endMs ?: Long.MAX_VALUE)
            if (hours.values.any { it > 0 }) return TodayStats.align(hours, anchor(date))
            return db.loadSlots(date.toString()).takeIf { s -> s.any { it > 0 } }?.let { TodayStats.rotate(it, slotStart) }
        }

        val running = if (live) DayClock.dayAt(context, nowMs)?.takeIf { it.label == today } ?: store.day(today) else null
        val steps = if (running == null) emptyMap() else WallLog.stepsFrom(context, DayRule.hourStart(running.startMs, zone))
        val history = (1..TodayStats.USUAL_WEEKS).mapNotNull { week ->
            val date = today.minusWeeks(week.toLong())
            slots(date)?.let { date to it }
        }.toMap()
        val from = anchor(today)
        return Pace(
            anchorMs = from,
            minute = ((nowMs - from) / 60_000L).toInt().coerceIn(0, TodayStats.ALIGNED_HOURS * 60),
            today = TodayStats.align(steps, from),
            history = history,
            date = today,
        )
    }
}
