package com.nvllz.stepsy.fork.trends

import android.content.Context
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.fork.data.HourProfile
import com.nvllz.stepsy.fork.data.InsightSplit
import com.nvllz.stepsy.fork.data.RecordStats
import com.nvllz.stepsy.fork.data.TrendStats
import com.nvllz.stepsy.fork.data.WeekSplit
import com.nvllz.stepsy.fork.data.DayStarts
import com.nvllz.stepsy.fork.day.DaySignal
import com.nvllz.stepsy.fork.day.DayStore
import com.nvllz.stepsy.fork.day.GoalHistory
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.DayPartStats
import com.nvllz.stepsy.util.PeriodReport
import com.nvllz.stepsy.util.ReportData
import com.nvllz.stepsy.util.ReportKind
import com.nvllz.stepsy.util.ReportPeriod
import com.nvllz.stepsy.util.Util.UnitSystem
import com.nvllz.stepsy.util.Util
import java.time.DayOfWeek
import java.time.LocalDate

/** The settings the stats screens read, loaded once per refresh so the UI never touches DataStore. */
data class StatsPrefs(
    val firstDow: DayOfWeek,
    val goal: Int,
    val datePattern: String,
    val hourlyOn: Boolean,
    val stepLengthCm: Float,
    val imperial: Boolean,
    val weightKg: Float,
    /** The goal each day had; [goal] is the one of now. */
    val goals: Goals = Goals.of(goal),
) {
    fun distance(steps: Long): Double = RecordStats.km(steps, stepLengthCm).let { if (imperial) it * MILES_PER_KM else it }
    fun kcal(steps: Long): Long = (steps * weightKg.toDouble() * 0.0005).toLong()

    companion object {
        const val MILES_PER_KM = 0.621371

        /** Reads the preferences; blocking, call off the main thread. */
        fun load(ctx: Context, goal: Int = AppPreferences.dailyGoalTarget): StatsPrefs = StatsPrefs(
            firstDow = DayOfWeek.of((AppPreferences.firstDayOfWeek + 5) % 7 + 1),
            goal = goal,
            goals = GoalHistory.sync(ctx, goal),
            datePattern = AppPreferences.dateFormatString,
            hourlyOn = AppPreferences.hourlyBreakdown,
            stepLengthCm = AppPreferences.stepLength,
            imperial = AppPreferences.unitSystem == UnitSystem.IMPERIAL,
            weightKg = AppPreferences.weight,
        )
    }
}

/** Everything one period of the Trends tab shows. */
class TrendsData(
    val report: PeriodReport,
    val split: InsightSplit,
    /** Steps per logged day of the period, up to today. */
    val days: Map<LocalDate, Int>,
    /** Average steps per weekday, Monday first, -1 for a weekday without data. */
    val weekdays: IntArray,
    val parts: DayPartStats?,
    val hours: HourProfile,
    val distance: Double,
    val kcal: Long,
    val median: Int? = null,
    val weekSplit: WeekSplit? = null,
    /** The period's total at the current pace; null unless it is still running. */
    val projection: Long? = null,
    /** When the sleep-based days started; null without any. */
    val dayStarts: DayStarts? = null,
) {
    val period: ReportPeriod get() = report.period
    val singleDay: Boolean get() = period.kind == ReportKind.CUSTOM && period.days == 1
}

/** What the Trends screen draws. [firstDate] null means nothing was ever logged. */
data class TrendsState(
    val prefs: StatsPrefs,
    val firstDate: LocalDate?,
    val today: LocalDate,
    val period: ReportPeriod,
    val data: TrendsData?,
)

class TrendsActions(
    val onKind: (ReportKind) -> Unit,
    val onShift: (Int) -> Unit,
    val onCustomRange: (LocalDate, LocalDate) -> Unit,
)

internal object TrendsLoader {
    /** Loads one period through upstream's report layer plus the fork's extra stats. Blocking. */
    fun load(ctx: Context, period: ReportPeriod, prefs: StatsPrefs): TrendsData {
        val app = ctx.applicationContext
        val db = Database.getInstance(app)
        val today = LocalDate.parse(Util.todayDateString())
        val live = if (AppPreferences.date == today.toString()) AppPreferences.steps else null
        val report = ReportData.load(app, period, prefs.goal, prefs.firstDow, live, prefs.goals)

        val end = minOf(period.end, today)
        val days = HashMap<LocalDate, Int>()
        if (!end.isBefore(period.start)) {
            for (e in db.getEntries(period.start.toString(), end.toString())) {
                val d = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: continue
                days[d] = maxOf(days[d] ?: -1, e.steps)
            }
        }
        if (live != null && today in period) days[today] = maxOf(days[today] ?: -1, live)

        val slots = if (end.isBefore(period.start)) emptyList()
        else db.loadSlotsRange(period.start.toString(), end.toString()).map { it.slots }

        return TrendsData(
            report = report,
            split = TrendStats.splitInsights(report.insights),
            days = days,
            weekdays = TrendStats.weekdayAverages(days),
            parts = runCatching { ReportData.loadDayParts(app, period) }.getOrNull(),
            hours = TrendStats.hourProfile(slots),
            distance = prefs.distance(report.totalSteps),
            kcal = prefs.kcal(report.totalSteps),
            median = TrendStats.median(days),
            weekSplit = TrendStats.weekSplit(days),
            projection = if (period.kind == ReportKind.CUSTOM) null else TrendStats.projection(days, period.start, period.end, today),
            dayStarts = if (end.isBefore(period.start)) null else dayStarts(app, period.start, end),
        )
    }

    /** Wall-clock start of every day in range that a wake-up started, not the fallback hour. */
    private fun dayStarts(ctx: Context, from: LocalDate, to: LocalDate): DayStarts? {
        val zone = java.time.ZoneId.systemDefault()
        val minutes = runCatching { DayStore.get(ctx).days(from, to) }.getOrDefault(emptyList())
            .filter { it.startBy == DaySignal.SCREEN || it.startBy == DaySignal.STEPS }
            .map { java.time.Instant.ofEpochMilli(it.startMs).atZone(zone).toLocalTime().let { t -> t.hour * 60 + t.minute } }
        return TrendStats.dayStarts(minutes)
    }
}
