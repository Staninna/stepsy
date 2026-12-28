package com.nvllz.stepsy.fork.widget

import android.content.Context
import com.nvllz.stepsy.R
import com.nvllz.stepsy.util.AppPreferences
import java.text.NumberFormat

/** The second line of the quick settings tile while counting runs: "5,620 of 8,000", or the steps alone without a goal. */
fun tileSubtitle(context: Context): String {
    val steps = AppPreferences.steps
    val goal = AppPreferences.dailyGoalTarget
    val number = NumberFormat.getIntegerInstance()
    return if (goal > 0) {
        context.getString(R.string.fork_tile_progress, number.format(steps), number.format(goal))
    } else {
        context.resources.getQuantityString(R.plurals.steps_formatted, steps, number.format(steps))
    }
}
