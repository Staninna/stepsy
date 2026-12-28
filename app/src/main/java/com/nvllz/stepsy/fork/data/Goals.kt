package com.nvllz.stepsy.fork.data

import java.time.LocalDate

/** The daily goal over time. A goal holds from its date until the next entry's date. */
class Goals(entries: Map<LocalDate, Int>) {
    private val entries = java.util.TreeMap(entries)

    /** The goal in force now, 0 for none. */
    val current: Int get() = entries.lastEntry()?.value ?: 0

    /** The goal [date] had. Days before the first entry have the first goal. */
    fun on(date: LocalDate): Int = (entries.floorEntry(date) ?: entries.firstEntry())?.value ?: 0

    /** Whether [steps] made the goal [date] had. A day without a goal is never made. */
    fun met(date: LocalDate, steps: Int): Boolean = on(date).let { it > 0 && steps >= it }

    /**
     * These goals with [goal] in force from [today]. Without any day [tracked] before today the
     * change is the first choice of a new user, so nothing older is kept. Going back to the goal
     * of yesterday on the same day leaves no trace.
     */
    fun change(goal: Int, today: LocalDate, tracked: Boolean): Goals {
        if (entries.isEmpty() || !tracked) return of(goal)
        // An entry after today means the clock was ahead when it was made.
        if (goal == current && entries.lastKey() <= today) return this
        val next = java.util.TreeMap(entries.headMap(today))
        if (next.isEmpty() || next.lastEntry().value != goal) next[today] = goal
        return Goals(next)
    }

    /**
     * These goals after an import that set the goal to [goal]. The export carries no goal history,
     * so days from a file get its goal, unless this phone knows of an earlier change.
     */
    fun afterImport(goal: Int, today: LocalDate): Goals =
        change(goal, today, tracked = entries.headMap(today).size > 1)

    fun toMap(): Map<LocalDate, Int> = entries.toMap()

    override fun equals(other: Any?) = other is Goals && entries == other.entries
    override fun hashCode() = entries.hashCode()
    override fun toString() = "Goals$entries"

    companion object {
        /** Stands for "always". */
        val START: LocalDate = LocalDate.of(1970, 1, 1)

        /** One goal for every day. */
        fun of(goal: Int) = Goals(mapOf(START to goal))
    }
}
