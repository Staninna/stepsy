package com.nvllz.stepsy.fork.live

import android.app.AlarmManager
import android.content.Context
import android.os.Handler
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.nvllz.stepsy.R

/**
 * Decides when the step notification is a status bar chip: from the first steps until [STAYS_MS]
 * after the last ones, then [stepBack] posts it as the quiet one again. The wait is an alarm and
 * not a delayed message, because a handler's clock stands still while the phone sleeps and the
 * chip would then outlive the walk. The alarm doesn't wake the phone, nobody sees the chip then.
 */
internal class LiveCount(context: Context, private val handler: Handler, private val stepBack: () -> Unit) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private var lastStepsAt: Long? = null

    val walking: Boolean get() = left() > 0

    fun onSteps(delta: Int) {
        if (delta <= 0) return
        val waiting = lastStepsAt != null
        lastStepsAt = SystemClock.elapsedRealtime()
        if (!waiting) wakeIn(STAYS_MS)
    }

    fun stop() {
        alarms.cancel(alarm)
        lastStepsAt = null
    }

    /** One alarm covers a walk of any length: it looks at the last steps and waits on when they are recent. */
    private val alarm: AlarmManager.OnAlarmListener = AlarmManager.OnAlarmListener {
        val left = left()
        if (left > 0) {
            wakeIn(left)
        } else {
            lastStepsAt = null
            stepBack()
        }
    }

    private fun left(): Long = lastStepsAt?.let { it + STAYS_MS - SystemClock.elapsedRealtime() } ?: 0L

    // An exact alarm to a listener needs no permission, only one to a PendingIntent does.
    private fun wakeIn(ms: Long) {
        alarms.setExact(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, "stepsy:live", alarm, handler)
    }

    companion object {
        const val STAYS_MS = 3 * 60_000L

        /** The bar toward [goal] on the live card, with a small walker at today's steps. */
        fun showProgress(context: Context, builder: NotificationCompat.Builder, steps: Int, goal: Int) {
            if (goal <= 0) return
            builder.setStyle(
                NotificationCompat.ProgressStyle()
                    .addProgressSegment(NotificationCompat.ProgressStyle.Segment(goal))
                    .setProgress(steps.coerceIn(0, goal))
                    .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_notification)),
            )
        }
    }
}
