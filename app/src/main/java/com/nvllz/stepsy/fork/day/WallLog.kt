package com.nvllz.stepsy.fork.day

import android.content.Context
import android.util.Log
import java.time.ZoneId

/**
 * Steps per wall-clock hour, fed by MotionService next to its hourly slots. New steps wait in
 * memory and reach [DayStore] when the service flushes its slots, the same moments upstream
 * writes. Reads merge both, so the live day boundary sees every step at once.
 */
internal object WallLog {
    private const val TAG = "ForkWallLog"
    private const val KEEP_MS = 7L * 24 * 3_600_000L

    private val lock = Any()
    private val pending = HashMap<Long, Int>()

    /** Stored hours from [storedFrom] on, cached. */
    private val stored = HashMap<Long, Int>()
    private var storedFrom = Long.MAX_VALUE

    /** Hook in MotionService.recordSlot: [delta] steps at [eventMs]. */
    fun add(eventMs: Long, delta: Int) {
        if (!DayClock.ready || delta <= 0) return
        val hour = DayRule.hourStart(eventMs, ZoneId.systemDefault())
        synchronized(lock) { pending[hour] = (pending[hour] ?: 0) + delta }
    }

    /**
     * Hook in MotionService.slotFor: upstream clamps hours past midnight into slot 0 or 23 when
     * they fall on another date than the open day. The fork keeps the real wall-clock hour.
     */
    fun wallSlot(minuteOfDay: Int, upstreamSlot: Int): Int =
        if (DayClock.ready) (minuteOfDay / 60).coerceIn(0, 23) else upstreamSlot

    /** Hook in MotionService.flushSlots: writes what waits in memory. */
    fun flush(context: Context) {
        if (!DayClock.ready) return
        synchronized(lock) {
            if (pending.isEmpty()) return
            runCatching { DayStore.get(context).addHours(pending) }
                .onSuccess {
                    for ((hour, steps) in pending) if (hour >= storedFrom) stored[hour] = (stored[hour] ?: 0) + steps
                    pending.clear()
                }
                .onFailure { Log.w(TAG, "Failed to save wall-clock hours", it) }
        }
    }

    /**
     * Hook in MotionService.seedSlots: upstream reloaded its slots from the database and dropped
     * the unsaved ones (after an import or a history rewrite), so the fork drops its own.
     */
    fun dropPending() = synchronized(lock) { pending.clear() }

    /** Forgets cached stored hours after the store changed underneath. */
    fun reset() = synchronized(lock) {
        stored.clear()
        storedFrom = Long.MAX_VALUE
    }

    /** Steps per hour from [fromMs] on, saved and pending. */
    fun stepsFrom(context: Context, fromMs: Long): Map<Long, Int> = synchronized(lock) {
        if (fromMs < storedFrom) {
            stored.clear()
            stored.putAll(DayStore.get(context).hours(fromMs))
            storedFrom = fromMs
        } else if (fromMs - storedFrom > KEEP_MS) {
            stored.keys.removeAll { it < fromMs }
            storedFrom = fromMs
        }
        val out = HashMap<Long, Int>()
        for ((hour, steps) in stored) if (hour >= fromMs) out[hour] = steps
        for ((hour, steps) in pending) if (hour >= fromMs) out[hour] = (out[hour] ?: 0) + steps
        out
    }
}
