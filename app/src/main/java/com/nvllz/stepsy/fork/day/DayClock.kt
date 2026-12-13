package com.nvllz.stepsy.fork.day

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.nvllz.stepsy.util.AppPreferences
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * Which logical day it is. With the sleep-based day on, the open day comes from [DayStore] and
 * [DayRule] walks the wall log forward from it, so the label changes the moment a waking hour
 * reaches enough steps, or at the fallback hour. Off, or before the first history rewrite has
 * stored an open day, every function returns null and upstream's fixed rule answers.
 *
 * The sleep-based day needs the hourly breakdown; with it off the fixed rule applies.
 */
internal object DayClock {
    private const val TAG = "ForkDayClock"
    private const val PREFS = "fork_day"
    private const val KEY_DYNAMIC = "dynamic_day"

    @Volatile private var app: Context? = null
    @Volatile private var hourly = true
    @Volatile private var open: DayBounds? = null
    @Volatile private var openLoaded = false

    val ready: Boolean get() = app != null

    /** Hook in App.onCreate. */
    fun init(context: Context) {
        app = context.applicationContext
        refresh()
    }

    /** Hook in Util.refreshDayStartCache: picks up the hourly breakdown setting. */
    fun refresh() {
        if (!ready) return
        hourly = runCatching { AppPreferences.hourlyBreakdown }.getOrDefault(true)
    }

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The "Day ends when you sleep" setting, on by default. */
    fun dynamicSetting(context: Context): Boolean = prefs(context).getBoolean(KEY_DYNAMIC, true)

    fun setDynamicSetting(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC, on).commit()
    }

    /** Whether the sleep-based day decides the label right now. */
    fun active(): Boolean {
        val context = app ?: return false
        return hourly && dynamicSetting(context)
    }

    /** The stored open day, cached. */
    fun openDay(): DayBounds? {
        val context = app ?: return null
        if (!openLoaded) {
            open = runCatching { DayStore.get(context).openDay() }.getOrNull()
            openLoaded = true
        }
        return open
    }

    /** Call after the stored days changed. */
    fun forgetOpenDay() {
        openLoaded = false
    }

    /** Days from the stored open day through the one running at [nowMs], by the sleep rule. */
    fun walkFromOpen(context: Context, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): List<DayBounds>? {
        val start = openDay() ?: return null
        val steps = WallLog.stepsFrom(context, start.startMs)
        return DayRule.walk(start.label, start.startMs, nowMs, zone) { steps[it] ?: 0 }
    }

    /** The day running at [nowMs]: by the sleep rule when active, else the stored day holding it. */
    fun dayAt(context: Context, nowMs: Long): DayBounds? =
        if (active()) walkFromOpen(context, nowMs)?.last()
        else runCatching { DayStore.get(context).dayAt(nowMs) }.getOrNull()

    /** Hook in Util.label. */
    fun label(ms: Long): String? {
        if (!active()) return null
        val context = app ?: return null
        return runCatching {
            val start = openDay() ?: return null
            if (ms < start.startMs) DayStore.get(context).dayAt(ms)?.label?.toString()
            else walkFromOpen(context, ms)?.last()?.label?.toString()
        }.onFailure { Log.w(TAG, "Falling back to the fixed day", it) }.getOrNull()
    }

    /** Hook in Util.nextLabelChangeMs: the fallback hour of the running day; waking rolls over on steps. */
    fun nextChangeMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!active()) return null
        val context = app ?: return null
        val current = runCatching { walkFromOpen(context, nowMs, zone)?.last() }.getOrNull() ?: return null
        return maxOf(DayRule.fallbackMs(current.label, zone), nowMs)
    }

    /** Hook in Util.calendar: midnight of the running day's date, like upstream builds it. */
    fun calendar(): Calendar? {
        val label = label(System.currentTimeMillis())?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return Calendar.getInstance().apply {
            firstDayOfWeek = AppPreferences.firstDayOfWeek
            clear()
            set(label.year, label.monthValue - 1, label.dayOfMonth, 0, 0, 0)
        }
    }

    /** Tests only: forget the app context. */
    internal fun resetForTest() {
        app = null
        hourly = true
        open = null
        openLoaded = false
    }
}
