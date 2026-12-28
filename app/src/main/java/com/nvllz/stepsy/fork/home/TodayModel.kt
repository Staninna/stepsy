package com.nvllz.stepsy.fork.home

import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.fork.data.TodayStats
import java.time.DayOfWeek
import java.time.LocalDate

/** Hourly steps of one day in display order: slot 0 is the first hour of the logical day. */
data class HourlyData(
    val slots: IntArray,
    /** Wall-clock hour of slot 0, the hour the day started. A day can have more than 24 slots. */
    val firstHour: Int,
    /** The running hour when the day is today. */
    val currentSlot: Int? = null,
    /** How far the running hour is, 0 to 60. */
    val currentMinute: Int = 60,
    /** The running total of a usual day of this weekday over the same hours; null without such a day. */
    val usual: TodayStats.UsualCurve? = null,
) {
    override fun equals(other: Any?) = other is HourlyData && slots.contentEquals(other.slots) &&
        firstHour == other.firstHour && currentSlot == other.currentSlot && currentMinute == other.currentMinute &&
        usual == other.usual

    override fun hashCode() = listOf(slots.contentHashCode(), firstHour, currentSlot, currentMinute, usual).hashCode()
}

/** Everything the Today tab shows, for one viewed day. */
data class TodayState(
    val today: LocalDate,
    val day: LocalDate,
    /** The viewed day in the user's date format. */
    val dateLabel: String,
    /** When the viewed day ran ("Since 07:00", "07:00 – 06:00"), with the sleep-based day on. */
    val span: String? = null,
    val steps: Int,
    /** The goal the viewed day had. */
    val goal: Int,
    val distance: String,
    val calories: String,
    val streak: Int,
    val week: List<LocalDate>,
    /** Daily totals for the week strip and the calendar, today's live count included. */
    val totals: Map<LocalDate, Int>,
    val minDate: LocalDate,
    val firstDayOfWeek: DayOfWeek,
    /** The goal each day had, for the week strip and the calendar. */
    val goals: Goals = Goals.of(goal),
    val paused: Boolean = false,
    val stepsBlocked: Boolean = false,
    /** Null without hourly data for the day. */
    val activeHours: Int? = null,
    /** Pace against a usual day of this weekday; today only. */
    val usual: TodayStats.Usual? = null,
    /** "Now" for [usual], as a time of day. */
    val usualTime: String = "",
    /** When the goal falls at a usual day's pace, as a time of day; today only, null when out of reach. */
    val goalEta: String? = null,
    /** The best total of any earlier day; today only. */
    val bestBefore: Int? = null,
    /** False when the user turned the hourly breakdown off in settings. */
    val hourlyEnabled: Boolean = true,
    /** Null when the day has no hourly data. */
    val hourly: HourlyData? = null,
    val chartLine: Boolean = true,
    val loading: Boolean = false,
) {
    val isToday: Boolean get() = day == today
    val reached: Boolean get() = goal > 0 && steps >= goal

    /** Today went past every day before it. */
    val newBest: Boolean get() = isToday && bestBefore != null && steps > bestBefore
}

/** What the Today tab can ask for. */
class TodayActions(
    val onSelectDay: (LocalDate) -> Unit = {},
    val onTogglePause: () -> Unit = {},
    val onPauseOptions: () -> Unit = {},
    /** Sets the viewed day's step count. */
    val onSaveSteps: (Int) -> Unit = {},
    val onFixSteps: () -> Unit = {},
    val onOpenGoals: () -> Unit = {},
    val onChartLine: (Boolean) -> Unit = {},
)
