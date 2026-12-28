package com.nvllz.stepsy.fork.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.fork.data.TodayStats
import com.nvllz.stepsy.fork.day.DayDisplay
import com.nvllz.stepsy.fork.day.DayHours
import com.nvllz.stepsy.fork.day.DayRule
import com.nvllz.stepsy.fork.day.GoalHistory
import com.nvllz.stepsy.fork.day.Pace
import com.nvllz.stepsy.fork.day.UsualPace
import com.nvllz.stepsy.ui.HourlyDay
import com.nvllz.stepsy.ui.applyHourlyLive
import com.nvllz.stepsy.ui.firstEntryDate
import com.nvllz.stepsy.ui.loadHourlyDay
import com.nvllz.stepsy.ui.stepsByDay
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Date
import java.util.Locale

/** What the loader reads from the database for one viewed day, before the live step count is applied. */
private class TodayData(
    val day: LocalDate,
    val totals: Map<LocalDate, Int>,
    val minDate: LocalDate,
    val hourly: HourlyDay?,
    /** Today against the same weekday of the last weeks; null for a past day. */
    val pace: Pace?,
    /** A usual day of this weekday over the chart's hours. */
    val usual: TodayStats.UsualCurve?,
    /** The goal each day had. */
    val goals: Goals,
    /** The day's hours by the fork's day bounds, when it has them. */
    val dayHours: DayHours?,
    val span: String?,
)

private fun loadTodayData(ctx: Context, day: LocalDate, today: LocalDate, hourlyEnabled: Boolean, goal: Int): TodayData {
    val dayHours = if (hourlyEnabled) DayDisplay.hours(ctx, day, day == today) else null
    val pace = when {
        !hourlyEnabled -> null
        day == today -> UsualPace.load(ctx, today)
        else -> UsualPace.loadPast(ctx, day)
    }
    val zone = ZoneId.systemDefault()
    val chartStart = dayHours?.let { DayRule.hourStart(it.bounds.startMs, zone) } ?: DayRule.fixedStart(day, AppPreferences.dayStartHour, zone)
    return TodayData(
        day = day,
        totals = stepsByDay(ctx),
        minDate = firstEntryDate(ctx),
        hourly = if (hourlyEnabled && dayHours == null) loadHourlyDay(ctx, day, 0) else null,
        pace = pace?.takeIf { day == today },
        usual = pace?.curve(chartStart, dayHours?.slots?.size ?: Database.SLOT_COUNT),
        goals = GoalHistory.sync(ctx, goal),
        dayHours = dayHours,
        span = DayDisplay.span(ctx, dayHours),
    )
}

/**
 * Builds the Today state for [day] from upstream's data layer. Database reads run on the IO
 * dispatcher and rerun when [version] changes; the live step count applies without a reload.
 */
@Composable
internal fun rememberTodayState(
    steps: Int,
    paused: Boolean,
    stepsBlocked: Boolean,
    day: LocalDate,
    chartLine: Boolean,
    version: Int,
): TodayState {
    val ctx = LocalContext.current
    val goal by remember { AppPreferences.dailyGoalTargetFlow() }
        .collectAsStateWithLifecycle(remember { AppPreferences.dailyGoalTarget })
    val hourlyEnabled by remember { AppPreferences.hourlyBreakdownFlow() }
        .collectAsStateWithLifecycle(remember { AppPreferences.hourlyBreakdown })
    val dayStartHour by remember { AppPreferences.dayStartHourFlow() }
        .collectAsStateWithLifecycle(remember { AppPreferences.dayStartHour })
    val firstDayOfWeek = remember { calendarDayToDayOfWeek(AppPreferences.firstDayOfWeek) }
    val dateFormat = remember { SimpleDateFormat(AppPreferences.dateFormatString, Locale.getDefault()) }
    val today = Util.logicalToday()

    var data by remember { mutableStateOf<TodayData?>(null) }
    LaunchedEffect(day, version, hourlyEnabled, dayStartHour, goal) {
        data = withContext(Dispatchers.IO) { loadTodayData(ctx.applicationContext, day, today, hourlyEnabled, goal) }
    }
    // Totals and the first date hold for every day; the hourly data waits for the viewed day's load.
    val anyDay = data
    val loaded = anyDay?.takeIf { it.day == day }

    val totals = (anyDay?.totals ?: emptyMap()) + (today to steps)
    val daySteps = if (day == today) steps else totals[day] ?: 0
    val nowWallMinute = Util.dateAndMinuteFor(System.currentTimeMillis()).second
    val dayHours = loaded?.dayHours
    val goals = anyDay?.goals ?: Goals.of(goal)

    val hourly = if (dayHours != null) {
        HourlyData(dayHours.slots, firstHour = dayHours.firstHour, currentSlot = dayHours.currentSlot)
            .takeIf { day == today || it.slots.any { s -> s > 0 } }
    } else {
        loaded?.hourly
            ?.let { if (day == today) applyHourlyLive(it, steps, dayStartHour * Database.SLOT_MINUTES) else it }
            ?.takeIf { day == today || (it.hasData && !it.beforeEra) }
            ?.let {
                val slot = TodayStats.displayMinute(nowWallMinute, dayStartHour) / 60
                HourlyData(it.slots, firstHour = dayStartHour, currentSlot = if (day == today) slot else null)
            }
    }

    val pace = loaded?.pace?.takeIf { day == today }
    val goalEta = pace?.goalEta(steps, goal, System.currentTimeMillis())?.let { Util.timeLabel(ctx, Util.dateAndMinuteFor(it).second) }

    return TodayState(
        today = today,
        day = day,
        dateLabel = dateFormat.format(Date(Util.dateStringToCalendarMillis(day.toString()))),
        span = loaded?.span,
        steps = daySteps,
        goal = if (day == today) goal else goals.on(day),
        goals = goals,
        distance = ctx.getString(R.string.distance_today, Util.stepsToDistance(daySteps), Util.distanceUnit()),
        calories = ctx.getString(R.string.calories, Util.formatKcal(Util.stepsToCalories(daySteps), ctx)),
        streak = TodayStats.goalStreak(totals, today, goals),
        week = weekOf(day, firstDayOfWeek),
        totals = totals,
        minDate = anyDay?.minDate ?: today,
        firstDayOfWeek = firstDayOfWeek,
        paused = paused,
        stepsBlocked = stepsBlocked,
        activeHours = hourly?.takeIf { it.slots.any { s -> s > 0 } }?.let { TodayStats.activeHours(it.slots) },
        usual = pace?.compared(),
        goalEta = goalEta,
        bestBefore = if (day == today && anyDay != null) TodayStats.bestBefore(anyDay.totals, today) else null,
        usualTime = Util.timeLabel(ctx, nowWallMinute),
        hourlyEnabled = hourlyEnabled,
        hourly = hourly?.copy(currentMinute = nowWallMinute % 60, usual = loaded?.usual),
        chartLine = chartLine,
        loading = loaded == null,
    )
}

/** java.util.Calendar's day numbers (1 = Sunday) to [DayOfWeek]. */
internal fun calendarDayToDayOfWeek(calendarDay: Int): DayOfWeek = DayOfWeek.of((calendarDay + 5) % 7 + 1)

/** The seven days of the week that holds [day], starting on [firstDay]. */
internal fun weekOf(day: LocalDate, firstDay: DayOfWeek): List<LocalDate> {
    val start = day.with(TemporalAdjusters.previousOrSame(firstDay))
    return (0L until 7L).map { start.plusDays(it) }
}
