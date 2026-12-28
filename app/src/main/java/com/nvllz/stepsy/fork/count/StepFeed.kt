package com.nvllz.stepsy.fork.count

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.nvllz.stepsy.BuildConfig

/**
 * Sensor readings typed in over adb, for debug builds on a device without a step counter. The
 * emulator has none, and without one the service stops at once. The reading goes through the same
 * handler as the sensor's:
 *
 *     adb shell am broadcast -a com.nvllz.stepsy.debug.READING -p com.nvllz.stepsy.debug --ei value 1200
 *
 * [BuildConfig.DEBUG] is a constant, so R8 drops all of this from a release.
 */
internal object StepFeed {
    private const val ACTION = "com.nvllz.stepsy.debug.READING"
    private var receiver: BroadcastReceiver? = null

    /** Whether this build stands in for a missing step counter. */
    @JvmStatic
    fun available(context: Context): Boolean =
        BuildConfig.DEBUG && !context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER)

    /** Hook in MotionService.onCreate. False: no feed, the service stops as it always did. */
    fun start(service: Context, handler: Handler, onReading: (Int, Long) -> Unit): Boolean {
        if (!BuildConfig.DEBUG || !available(service)) return false
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val value = intent.getIntExtra("value", -1)
                if (value >= 0) onReading(value, SystemClock.elapsedRealtimeNanos())
            }
        }
        ContextCompat.registerReceiver(service, r, IntentFilter(ACTION), null, handler, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
        return true
    }

    /** Hook in MotionService.onDestroy. */
    fun stop(service: Context) {
        if (!BuildConfig.DEBUG) return
        receiver?.let { r -> runCatching { service.unregisterReceiver(r) } }
        receiver = null
    }
}
