package com.nvllz.stepsy.fork.common

import android.content.Context
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.data.TodayStats

/** How long [steps] take to walk, "24 minutes" or "1 h 40 min". */
fun walkingTime(context: Context, steps: Int): String {
    val minutes = TodayStats.walkMinutes(steps)
    return when {
        minutes < 90 -> context.resources.getQuantityString(R.plurals.fork_walk_minutes, minutes, minutes)
        minutes % 60 == 0 -> context.getString(R.string.fork_walk_hours, minutes / 60)
        else -> context.getString(R.string.fork_walk_hours_minutes, minutes / 60, minutes % 60)
    }
}
