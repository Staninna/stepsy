package com.nvllz.stepsy.fork.day

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.util.Log
import com.nvllz.stepsy.service.MotionService
import com.nvllz.stepsy.util.AppPreferences

/**
 * Records when the screen goes on, off and gets unlocked, for the sleep rule. MotionService runs
 * all day, so it registers the receiver (these broadcasts only reach receivers registered at
 * runtime and need no permission) and writes a recording marker each time it does, so the rule
 * can tell "screen not used" from "not recorded".
 *
 * A screen event can start the next day: a session long enough to count as waking does, once it
 * lasts [DayRule.BRIEF_SESSION_MINUTES]. Each event and a check timed for that moment compare
 * the label with the service's day and hand a change to the service as a forced update, the path
 * its midnight alarm takes.
 */
internal object ScreenLog {
    private const val TAG = "ForkScreenLog"
    private const val KEEP_MS = 60L * 24 * 3_600_000L
    private const val CACHE_SPAN_MS = 7L * 24 * 3_600_000L
    private const val CHECK_SLACK_MS = 1_000L

    private val lock = Any()

    /** Stored events from [cachedFrom] on, plus the ones recorded since. */
    private var cached = ArrayList<ScreenEvent>()
    private var cachedFrom = Long.MAX_VALUE

    @Volatile private var receiver: BroadcastReceiver? = null
    @Volatile private var registeredOn: Context? = null
    @Volatile private var handler: Handler? = null
    private val check = Runnable { registeredOn?.let { checkRollover(it) } }

    /** Whether this process records screen events right now. */
    val recording: Boolean get() = receiver != null

    /** Tests set the clock. */
    @Volatile internal var clock: () -> Long = System::currentTimeMillis

    /** Hook in MotionService.onCreate, on the service thread: registers the receiver there. */
    fun start(service: Context, handler: Handler) {
        if (!DayClock.ready || receiver != null) return
        runCatching {
            val now = clock()
            prune(service, now)
            record(service, now, ScreenTimeline.START)
            val on = (service.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
            record(service, now, if (on) ScreenTimeline.ON else ScreenTimeline.OFF)

            val r = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = onEvent(service, intent.action)
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            // Exported: SystemUI, an app and not the system, sends USER_PRESENT, and a receiver
            // that isn't exported never gets it. All three are protected broadcasts that only
            // the system and SystemUI can send.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                service.registerReceiver(r, filter, null, handler, Context.RECEIVER_EXPORTED)
            } else {
                service.registerReceiver(r, filter, null, handler)
            }
            this.handler = handler
            registeredOn = service
            receiver = r
            scheduleCheck(now)
        }.onFailure { Log.w(TAG, "Could not start recording the screen", it) }
    }

    /** Hook in MotionService.onDestroy. */
    fun stop(service: Context) {
        val r = receiver ?: return
        receiver = null
        handler?.removeCallbacks(check)
        handler = null
        registeredOn = null
        runCatching { service.unregisterReceiver(r) }
        runCatching { record(service, clock(), ScreenTimeline.STOP) }
            .onFailure { Log.w(TAG, "Could not mark the end of screen recording", it) }
    }

    private fun onEvent(context: Context, action: String?) {
        val type = when (action) {
            Intent.ACTION_SCREEN_ON -> ScreenTimeline.ON
            Intent.ACTION_SCREEN_OFF -> ScreenTimeline.OFF
            Intent.ACTION_USER_PRESENT -> ScreenTimeline.UNLOCK
            else -> return
        }
        runCatching {
            val now = clock()
            record(context, now, type)
            checkRollover(context)
            scheduleCheck(now)
        }.onFailure { Log.w(TAG, "Could not record a screen event", it) }
    }

    /** Times [check] for when the running session would start the next day. */
    private fun scheduleCheck(now: Long) {
        val h = handler ?: return
        h.removeCallbacks(check)
        if (!DayClock.active()) return
        val at = timeline(registeredOn ?: return, DayClock.openDay()?.startMs ?: return).pendingRealAt(now) ?: return
        h.postDelayed(check, at - now + CHECK_SLACK_MS)
    }

    /** Hands a day change to the service when the label moved on from the service's day. */
    internal fun checkRollover(context: Context) {
        if (!DayClock.active()) return
        val label = DayClock.label(clock()) ?: return
        if (label == AppPreferences.date) return
        runCatching {
            context.startService(Intent(context, MotionService::class.java).putExtra("FORCE_UPDATE", true))
        }.onFailure { Log.w(TAG, "Could not hand the day change to the service", it) }
    }

    /** Drops events older than [KEEP_MS]; at every start and every rollover. */
    fun prune(context: Context, now: Long = clock()) {
        runCatching { DayStore.get(context).pruneScreen(now - KEEP_MS) }
            .onFailure { Log.w(TAG, "Could not prune screen events", it) }
        dropCache()
    }

    private fun record(context: Context, ms: Long, type: Int) {
        DayStore.get(context).addScreen(ms, type)
        synchronized(lock) { if (cachedFrom != Long.MAX_VALUE) cached.add(ScreenEvent(ms, type)) }
    }

    /** The screen timeline from [fromMs] on, for the running days. */
    fun timeline(context: Context, fromMs: Long): ScreenTimeline = synchronized(lock) {
        if (fromMs < cachedFrom || fromMs - cachedFrom > CACHE_SPAN_MS) {
            cached = ArrayList(DayStore.get(context).screenEvents(fromMs))
            cachedFrom = fromMs
        }
        ScreenTimeline.of(cached, recording)
    }

    /** Every stored screen event, for a full history re-split. */
    fun timelineAll(context: Context): ScreenTimeline = ScreenTimeline.of(DayStore.get(context).screenEvents(), recording)

    fun dropCache() = synchronized(lock) {
        cached = ArrayList()
        cachedFrom = Long.MAX_VALUE
    }

    /** Tests only. */
    internal fun resetForTest() {
        receiver = null
        handler = null
        registeredOn = null
        clock = System::currentTimeMillis
        dropCache()
    }
}
