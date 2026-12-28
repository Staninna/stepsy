package com.nvllz.stepsy.fork.count

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.AtomicFile
import android.util.Log
import java.io.File

/**
 * The step sensor's reading at the moment [steps] was saved for [date]. The sensor counts from the
 * last boot and keeps counting while the app is dead, so after an app update or a killed process
 * the difference with the next reading is exactly what wasn't counted yet.
 */
internal data class StepReading(val value: Int, val boot: Int, val elapsedMs: Long, val date: String, val steps: Int) {

    /**
     * The reading to count on from, or [NONE] when it can't be trusted and the next reading only
     * sets a new start. It holds within one boot, for the count it was saved with. After
     * [MAX_AGE_MS] nobody can say which day the steps belong to, so an app that sat without its
     * permission for a week doesn't add that week to today.
     */
    fun baseline(boot: Int, elapsedMs: Long, date: String, steps: Int, paused: Boolean): Int = when {
        paused || value < 0 || boot < 0 -> NONE
        boot != this.boot || elapsedMs < this.elapsedMs -> NONE
        elapsedMs - this.elapsedMs > MAX_AGE_MS -> NONE
        date != this.date || steps != this.steps -> NONE
        else -> value
    }

    fun encode(): String = listOf(value, boot, elapsedMs, date, steps).joinToString(";")

    companion object {
        /** MotionService's "no reading yet". */
        const val NONE = -1
        const val MAX_AGE_MS = 24L * 3_600_000L

        fun parse(text: String): StepReading? {
            val p = text.trim().split(";")
            if (p.size != 5) return null
            return StepReading(
                p[0].toIntOrNull() ?: return null,
                p[1].toIntOrNull() ?: return null,
                p[2].toLongOrNull() ?: return null,
                p[3],
                p[4].toIntOrNull() ?: return null,
            )
        }
    }
}

/**
 * Keeps the last [StepReading] in `noBackupFilesDir`: a reading of this phone's sensor means
 * nothing on the next one.
 */
internal object StepReadings {
    private const val TAG = "ForkStepReadings"
    private const val FILE = "fork_step_reading"

    @Volatile private var last: StepReading? = null

    /**
     * Hook in MotionService, right after each write of today's count. [value] is the reading that
     * count includes. Without one, or while counting is paused, the saved reading goes away.
     */
    fun save(context: Context, value: Int, date: String, steps: Int, paused: Boolean) {
        if (paused || value < 0) return clear(context)
        val same = last?.takeIf { it.value == value && it.date == date && it.steps == steps }
        if (same != null) return
        val reading = StepReading(value, boot(context), SystemClock.elapsedRealtime(), date, steps)
        val file = file(context)
        runCatching {
            val out = file.startWrite()
            try {
                out.write(reading.encode().toByteArray())
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
            last = reading
        }.onFailure { Log.w(TAG, "Could not save the sensor reading", it) }
    }

    /** Hook where counting pauses: steps from here on don't count. */
    fun clear(context: Context) {
        last = null
        file(context).delete()
    }

    /** Hook in MotionService.onCreate: the reading to go on from, or [StepReading.NONE]. */
    fun restore(context: Context, date: String, steps: Int, paused: Boolean): Int {
        last = null
        val saved = runCatching { StepReading.parse(String(file(context).readFully())) }.getOrNull() ?: return StepReading.NONE
        return saved.baseline(boot(context), SystemClock.elapsedRealtime(), date, steps, paused)
    }

    private fun boot(context: Context): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, FILE))
}
