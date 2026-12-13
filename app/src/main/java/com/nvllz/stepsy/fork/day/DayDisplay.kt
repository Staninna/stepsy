package com.nvllz.stepsy.fork.day

import android.content.Context
import com.nvllz.stepsy.R
import com.nvllz.stepsy.util.Util
import java.time.LocalDate
import java.time.ZoneId

/** One day's hours for the Today chart, from the day's start hour on, in order. */
internal class DayHours(
    val bounds: DayBounds,
    /** Steps per hour; slot 0 is the hour the day started. */
    val slots: IntArray,
    /** Wall-clock hour of slot 0. */
    val firstHour: Int,
    /** The running hour when the day is still open. */
    val currentSlot: Int?,
)

internal object DayDisplay {
    private const val HOUR_MS = 3_600_000L
    private const val MIN_SLOTS = 24

    /**
     * Hours of the day labelled [day] from the fork's day bounds, or null when there are none
     * (days from before hourly tracking, or before the first history re-split). The open day shows
     * at least [MIN_SLOTS] hours, the ones still to come empty.
     */
    fun hours(context: Context, day: LocalDate, isToday: Boolean, nowMs: Long = System.currentTimeMillis()): DayHours? {
        if (!DayClock.ready) return null
        val zone = ZoneId.systemDefault()
        val bounds = runCatching {
            val running = if (isToday) DayClock.dayAt(context, nowMs) else null
            running?.takeIf { it.label == day } ?: DayStore.get(context).day(day)
        }.getOrNull() ?: return null
        val open = bounds.endMs == null || (isToday && nowMs < bounds.endMs)
        val start = DayRule.hourStart(bounds.startMs, zone)
        val end = if (open) maxOf(DayRule.hourStart(nowMs, zone) + HOUR_MS, start + MIN_SLOTS * HOUR_MS) else bounds.endMs!!
        val count = ((end - start + HOUR_MS - 1) / HOUR_MS).toInt().coerceAtLeast(1)
        val steps = WallLog.stepsFrom(context, start)
        val slots = IntArray(count) { steps[start + it * HOUR_MS] ?: 0 }
        val current = if (open) ((DayRule.hourStart(nowMs, zone) - start) / HOUR_MS).toInt().coerceIn(0, count - 1) else null
        return DayHours(bounds, slots, DayRule.hourOfDay(start, zone), current)
    }

    /**
     * "Since 07:00" for the open day, "07:00 – 06:00" for a past one, followed by what started the
     * day when the sleep rule decided it ("Since 09:00 · first phone use"); null while the fixed
     * rule applies.
     */
    fun span(context: Context, hours: DayHours?): String? {
        if (hours == null || !DayClock.active()) return null
        val zone = ZoneId.systemDefault()
        val start = Util.timeLabel(context, DayRewrite.minuteOfDay(hours.bounds.startMs, zone))
        val end = hours.bounds.endMs
        val span = if (hours.currentSlot != null || end == null) context.getString(R.string.fork_day_since, start)
        else context.getString(R.string.fork_day_span, start, Util.timeLabel(context, DayRewrite.minuteOfDay(end, zone)))
        val by = when (hours.bounds.startBy) {
            DaySignal.SCREEN -> R.string.fork_day_by_screen
            DaySignal.STEPS -> R.string.fork_day_by_steps
            DaySignal.CUTOFF -> R.string.fork_day_by_cutoff
            null -> return span
        }
        return context.getString(R.string.fork_day_span_by, span, context.getString(by))
    }
}
