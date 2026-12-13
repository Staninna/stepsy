package com.nvllz.stepsy.fork.day

/** One stored screen event: [type] is one of the [ScreenTimeline] event types. */
data class ScreenEvent(val ms: Long, val type: Int)

/** The screen on from [startMs] until [endMs]; null while it is still on. */
data class ScreenSession(val startMs: Long, val endMs: Long?)

/** The screen receiver was registered from [startMs] until [endMs]; null while it still is. */
data class ScreenSpan(val startMs: Long, val endMs: Long?)

/**
 * Screen use and when it was being recorded, built from the stored events. Pure; [DayRule] reads it.
 *
 * A recording span opens at a [START] marker and closes at a [STOP] marker. A process that died
 * leaves no [STOP]: its span ends at its last recorded event, because every process start writes
 * a new [START] first, so the events up to the next [START] prove the same receiver was alive.
 * Spans less than [DayRule.BRIEF_SESSION_MINUTES] apart count as one: a gap that short can only
 * hide a session too short to count as waking.
 *
 * Screen-on bursts less than [DayRule.SESSION_JOIN_SECONDS] apart form one session.
 */
class ScreenTimeline(val sessions: List<ScreenSession>, val spans: List<ScreenSpan>) {

    /** Whether one recording span holds all of [fromMs]..[toMs]. */
    fun covered(fromMs: Long, toMs: Long): Boolean =
        spans.any { it.startMs <= fromMs && (it.endMs == null || it.endMs >= toMs) }

    /**
     * When the session running at [nowMs] becomes long enough to count as waking, or null when
     * none is running or it already counts.
     */
    fun pendingRealAt(nowMs: Long): Long? {
        val running = sessions.lastOrNull { it.startMs <= nowMs && (it.endMs == null || it.endMs > nowMs) } ?: return null
        val at = running.startMs + DayRule.BRIEF_SESSION_MS
        return at.takeIf { it > nowMs }
    }

    companion object {
        const val OFF = 0
        const val ON = 1
        const val UNLOCK = 2
        const val START = 3
        const val STOP = 4

        val EMPTY = ScreenTimeline(emptyList(), emptyList())

        /**
         * Builds the timeline from [events] in recording order. [live] says the last span's
         * receiver is still registered, so that span and a session still on run on until now.
         */
        fun of(events: List<ScreenEvent>, live: Boolean): ScreenTimeline {
            val sessions = ArrayList<ScreenSession>()
            val spans = ArrayList<ScreenSpan>()
            var spanStart: Long? = null
            var sessionStart: Long? = null
            var last = Long.MIN_VALUE

            fun closeSession(at: Long) {
                sessionStart?.let { sessions.add(ScreenSession(it, maxOf(it, at))) }
                sessionStart = null
            }
            fun closeSpan(at: Long) {
                val start = spanStart ?: return
                closeSession(at)
                spans.add(ScreenSpan(start, maxOf(start, at)))
                spanStart = null
            }

            for (e in events) {
                when (e.type) {
                    START -> {
                        closeSpan(last)
                        spanStart = e.ms
                    }
                    STOP -> closeSpan(e.ms)
                    ON, UNLOCK -> if (spanStart != null && sessionStart == null) {
                        val prev = sessions.lastOrNull()
                        if (prev?.endMs != null && e.ms - prev.endMs < DayRule.SESSION_JOIN_MS) {
                            sessions.removeAt(sessions.size - 1)
                            sessionStart = prev.startMs
                        } else {
                            sessionStart = e.ms
                        }
                    }
                    OFF -> closeSession(e.ms)
                }
                last = maxOf(last, e.ms)
            }
            if (spanStart != null) {
                if (live) {
                    spans.add(ScreenSpan(spanStart!!, null))
                    sessionStart?.let { sessions.add(ScreenSession(it, null)) }
                } else {
                    closeSpan(last)
                }
            }
            return ScreenTimeline(sessions, joinSpans(spans))
        }

        private fun joinSpans(spans: List<ScreenSpan>): List<ScreenSpan> {
            val out = ArrayList<ScreenSpan>()
            for (span in spans) {
                val prev = out.lastOrNull()
                if (prev?.endMs != null && span.startMs - prev.endMs <= DayRule.BRIEF_SESSION_MS) {
                    out[out.size - 1] = ScreenSpan(prev.startMs, span.endMs?.let { maxOf(it, prev.endMs) })
                } else {
                    out.add(span)
                }
            }
            return out
        }
    }
}
