package com.nvllz.stepsy.fork.day

import android.content.Context
import android.util.Log
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import java.time.LocalDate

/**
 * Remembers which daily goal held on which day, in [DayStore], so a new goal leaves the days
 * before it alone. Upstream only keeps the goal of now in its settings. That stays the setting;
 * [sync] writes down a change wherever it was made.
 */
internal object GoalHistory {
    private const val TAG = "ForkGoalHistory"
    private val lock = Any()

    /** The goals as stored, without writing anything. Blocking. */
    fun read(context: Context): Goals = runCatching { DayStore.get(context).goals() }
        .getOrNull()?.takeIf { it.isNotEmpty() }?.let(::Goals) ?: Goals.of(AppPreferences.dailyGoalTarget)

    /**
     * The goals, after noting [goal] from today on when it is new. The first call gives all days so
     * far the goal of now, the one they were measured against until then. Blocking.
     */
    fun sync(context: Context, goal: Int = AppPreferences.dailyGoalTarget): Goals =
        update(context) { change(goal, it, tracked(context, it)) }

    /** Hook in [DayHistory.afterImport]: the import brought its own goal and history. */
    fun afterImport(context: Context) {
        update(context) { afterImport(AppPreferences.dailyGoalTarget, it) }
    }

    private fun update(context: Context, change: Goals.(LocalDate) -> Goals): Goals = synchronized(lock) {
        runCatching {
            val stored = Goals(DayStore.get(context).goals())
            val next = stored.change(LocalDate.parse(Util.todayDateString()))
            if (next != stored) DayStore.get(context).replaceGoals(next.toMap())
            next
        }.onFailure { Log.w(TAG, "Could not keep the goal history", it) }.getOrNull() ?: read(context)
    }

    private fun tracked(context: Context, today: LocalDate): Boolean {
        val first = Database.getInstance(context).firstEntry ?: return false
        return first < today.toString()
    }
}
