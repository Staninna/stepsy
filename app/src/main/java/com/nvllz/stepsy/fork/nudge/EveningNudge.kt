package com.nvllz.stepsy.fork.nudge

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.walkingTime
import com.nvllz.stepsy.fork.day.DayClock
import com.nvllz.stepsy.fork.day.UsualPace
import com.nvllz.stepsy.service.MuteEncouragingReceiver
import com.nvllz.stepsy.ui.MainActivity
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.NotificationChannels
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * One message a day at a chosen time, only when today isn't heading for the goal. It takes the
 * place of upstream's percent reminders and keeps their switch, their channel and their mute button.
 */
internal object EveningNudge {
    const val DEFAULT_MINUTE = 19 * 60
    const val NOTIFICATION_ID = 1003

    /** An alarm this late has lost its use: the phone was off, or its clock jumped ahead. */
    private const val LATE_MINUTES = 120
    private const val STAYS_MS = 4 * 60 * 60_000L
    private const val TAG = "EveningNudge"

    /** Minute of the day. In the app's own settings, so it goes along in exports. */
    private val KEY_MINUTE = intPreferencesKey("fork_nudge_minute")

    /** The last day a message went out, kept out of exports. */
    private const val KEY_DAY = "nudge_day"

    fun minuteFlow(): Flow<Int> =
        AppPreferences.dataStore.data.map { (it[KEY_MINUTE] ?: DEFAULT_MINUTE).coerceIn(0, 24 * 60 - 1) }

    val minute: Int get() = runBlocking { minuteFlow().first() }

    suspend fun setMinute(context: Context, minute: Int) {
        AppPreferences.dataStore.edit { it[KEY_MINUTE] = minute }
        schedule(context)
    }

    /** The next moment after [nowMs] at which a clock in [zone] says [minute]. */
    fun next(nowMs: Long, minute: Int, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val time = LocalTime.of(minute / 60, minute % 60)
        return generateSequence(today) { it.plusDays(1) }
            .map { it.atTime(time).atZone(zone).toInstant().toEpochMilli() }
            .first { it > nowMs }
    }

    /**
     * Sets the one alarm, or takes it away when the nudge is off. Runs with upstream's midnight
     * alarm: at every start of the service, so after a reboot and an update, after a change of the
     * clock or the time zone, and once a day.
     */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, NOTIFICATION_ID, Intent(context, NudgeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!AppPreferences.encouragingNotifications) return alarms.cancel(intent)
        val at = next(System.currentTimeMillis(), minute, ZoneId.systemDefault())
        // Battery optimization off allows exact alarms too. Without it Android may be up to an hour late.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    /** Sends today's message if there is reason to. Reads the database. */
    fun check(context: Context) {
        if (!AppPreferences.encouragingNotifications || AppPreferences.isPaused) return
        val now = System.currentTimeMillis()
        if (Math.floorMod(Util.dateAndMinuteFor(now).second - minute, 24 * 60) > LATE_MINUTES) return
        val today = Util.logicalToday()
        // The saved count is from another day: nothing was counted today, so there is nothing to say about it.
        if (AppPreferences.date != today.toString()) return
        val goal = AppPreferences.dailyGoalTarget
        val steps = AppPreferences.steps
        if (goal <= 0 || steps >= goal) return
        // Without past weeks to go by, being short of the goal is reason enough.
        if (UsualPace.load(context, today, now)?.goalEta(steps, goal, now) != null) return

        val prefs = DayClock.prefs(context)
        if (prefs.getString(KEY_DAY, null) == today.toString()) return
        prefs.edit().putString(KEY_DAY, today.toString()).commit()
        post(context, goal - steps)
    }

    /** What the message looks like, from the settings page. */
    fun sample(context: Context, steps: Int, goal: Int) = post(context, if (goal > steps) goal - steps else goal / 4)

    private fun post(context: Context, left: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationChannels.ensureAll(context)
        val steps = context.resources.getQuantityString(R.plurals.steps_formatted, left, NumberFormat.getIntegerInstance().format(left))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val mute = PendingIntent.getBroadcast(
            context, NOTIFICATION_ID,
            Intent(context, MuteEncouragingReceiver::class.java).putExtra(MuteEncouragingReceiver.EXTRA_NOTIFICATION_ID, NOTIFICATION_ID),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        NotificationManagerCompat.from(context).notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, NotificationChannels.REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.fork_nudge_title, steps))
                .setContentText(context.getString(R.string.fork_nudge_text, walkingTime(context, left)))
                .setContentIntent(open)
                .addAction(R.drawable.ic_notification, context.getString(R.string.mute_notifications_action), mute)
                .setAutoCancel(true)
                .setTimeoutAfter(STAYS_MS)
                .build(),
        )
    }

    /** The alarm's end. The next alarm is set first, so a failing check can't stop the series. */
    fun onAlarm(context: Context) {
        schedule(context)
        runCatching { check(context) }.onFailure { Log.w(TAG, "No nudge today", it) }
    }
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread(name = "nudge") {
            try {
                EveningNudge.onAlarm(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
