package com.nvllz.stepsy.fork.day

import com.nvllz.stepsy.util.Util
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Re-splitting step history over new day bounds, as pure functions over plain data. Upstream keeps
 * a total per date (History) and 24 hourly slots per date indexed by wall-clock hour (Slots); the
 * fork keeps steps per wall-clock hour (the wall log). Only the hourly part moves between days:
 * whatever a day has beyond its slots (days from before hourly tracking, manual edits, steps the
 * slots missed) stays on its date.
 */
object DayRewrite {
    private const val SLOT_COUNT = 24

    /** A rewritten history: day totals and hourly slots (date, wall hour, steps), both by date. */
    class Result(val totals: List<Pair<String, Int>>, val slots: List<Triple<String, Int, Int>>)

    /**
     * The wall-clock hour of slot [hour] stored under date [label] while upstream's fixed rule
     * "day starts at [dayStartHour]" was in force: the hour on [label] itself, or on the day
     * before or after when the shifted day reaches into it.
     */
    fun wallHourOf(label: LocalDate, hour: Int, dayStartHour: Int, zone: ZoneId): Long {
        val target = label.toString()
        for (date in listOf(label, label.minusDays(1), label.plusDays(1))) {
            val ms = DayRule.at(date, hour, zone)
            if (Util.labelWith(dayStartHour, ms, zone) == target) return ms
        }
        return DayRule.at(label, hour, zone)
    }

    /** Upstream slots turned into a wall log (hour start ms to steps). */
    fun bootstrap(slots: List<Triple<String, Int, Int>>, dayStartHour: Int, zone: ZoneId): Map<Long, Int> {
        val hours = HashMap<Long, Int>()
        for ((date, hour, steps) in slots) {
            if (steps <= 0 || hour !in 0 until SLOT_COUNT) continue
            val label = runCatching { LocalDate.parse(date) }.getOrNull() ?: continue
            val ms = wallHourOf(label, hour, dayStartHour, zone)
            hours[ms] = (hours[ms] ?: 0) + steps
        }
        return hours
    }

    /**
     * Sleep-based days over the whole wall log, from its first hour with steps through [nowMs],
     * with [screen] use for the nights it covers. Without any logged hour, one open day from [emptyStart].
     */
    fun dynamicDays(hours: Map<Long, Int>, nowMs: Long, zone: ZoneId, emptyStart: Long, screen: ScreenTimeline? = null): List<DayBounds> {
        val first = hours.filterValues { it > 0 }.keys.minOrNull()?.let { DayRule.hourStart(it, zone) } ?: emptyStart
        return DayRule.walk(DayRule.dateOf(first, zone), first, maxOf(nowMs, first), zone, screen) { hours[it] ?: 0 }
    }

    /** Wall hours summed per day of [days], folded onto 24 slots by hour of day. Hours outside every day are left out. */
    fun fold(hours: Map<Long, Int>, days: List<DayBounds>, zone: ZoneId): Map<LocalDate, IntArray> {
        val starts = days.map { it.startMs }
        val out = LinkedHashMap<LocalDate, IntArray>()
        for ((ms, steps) in hours) {
            if (steps == 0) continue
            var i = starts.binarySearch(ms)
            if (i < 0) i = -i - 2
            if (i < 0) continue
            val day = days[i]
            if (ms !in day) continue
            out.getOrPut(day.label) { IntArray(SLOT_COUNT) }[DayRule.hourOfDay(ms, zone)] += steps
        }
        return out
    }

    /**
     * New totals and slots over [days], whose hours are all in [hours]. The wall log holds every
     * hour the slots held, so every date with slots is rewritten too. Per rewritten date:
     * `new total = old total - old slot sum + new slot sum`, never below 0. Other dates keep their
     * total. A rewritten date after the last day that ends up empty is dropped: a fixed day start
     * before midnight files late-evening steps under tomorrow, and an empty row there would show
     * as a day that hasn't happened yet.
     */
    fun rewrite(
        oldTotals: Map<String, Int>,
        oldSlots: List<Triple<String, Int, Int>>,
        hours: Map<Long, Int>,
        days: List<DayBounds>,
        zone: ZoneId,
    ): Result {
        val inRange = days.mapTo(HashSet()) { it.label.toString() }
        oldSlots.mapTo(inRange) { it.first }
        val lastLabel = days.last().label.toString()
        val oldSlotSum = HashMap<String, Int>()
        for ((date, _, steps) in oldSlots) oldSlotSum[date] = (oldSlotSum[date] ?: 0) + steps
        val folded = fold(hours, days, zone).mapKeys { it.key.toString() }

        val totals = sortedMapOf<String, Int>()
        for ((date, total) in oldTotals) if (date !in inRange) totals[date] = total
        for (date in inRange) {
            val old = oldTotals[date]
            val fresh = folded[date]?.sum() ?: 0
            val total = ((old ?: 0) - (oldSlotSum[date] ?: 0) + fresh).coerceAtLeast(0)
            if (total == 0 && date > lastLabel) continue
            if (old != null || total > 0) totals[date] = total
        }

        val slots = ArrayList<Triple<String, Int, Int>>()
        for ((date, array) in folded) for (h in array.indices) if (array[h] > 0) slots.add(Triple(date, h, array[h]))
        slots.sortWith(compareBy({ it.first }, { it.second }))
        return Result(totals.toList(), slots)
    }

    /** Hours of a day, in order, from its start through [untilMs] (exclusive end for closed days). */
    fun hoursOf(day: DayBounds, untilMs: Long, zone: ZoneId): List<Long> {
        val out = ArrayList<Long>()
        val end = day.endMs ?: untilMs
        var h = DayRule.hourStart(day.startMs, zone)
        while (h < end) {
            out.add(h)
            h += 3_600_000L
        }
        return out
    }

    /** "HH:mm"-style minute of day of [ms], for labels. */
    fun minuteOfDay(ms: Long, zone: ZoneId): Int {
        val t: LocalTime = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), zone).toLocalTime()
        return t.hour * 60 + t.minute
    }
}
