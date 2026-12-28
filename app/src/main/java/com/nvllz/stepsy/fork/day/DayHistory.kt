package com.nvllz.stepsy.fork.day

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.documentfile.provider.DocumentFile
import com.nvllz.stepsy.service.MidnightResetReceiver
import com.nvllz.stepsy.service.MotionService
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.BackupExport
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * Keeps upstream's history (totals and hourly slots per date) split by the day rule in force:
 * a one-time re-split on first start, a full re-split when the setting changes or a backup is
 * imported, and a two-day re-split at every live rollover so the waking hour moves to the new day.
 * Re-splits use the screen log for the nights it covers; it starts empty, so an upgrade has
 * nothing to re-split for.
 */
internal object DayHistory {
    private const val TAG = "ForkDayHistory"
    private const val KEY_BOOTSTRAPPED = "wall_log_bootstrapped"
    private const val KEY_MIGRATED = "history_resplit"
    internal const val BACKUP_DIR = "fork_backups"
    internal const val BACKUP_PREFIX = "before-dynamic-day-"
    private const val BACKUPS_KEPT = 3
    private const val ALL_SLOTS = (1L shl Database.SLOT_COUNT) - 1

    private val lock = Any()

    /**
     * Hook in MotionService.onCreate, before the service loads its state: on the first start of
     * this version, builds the wall log from upstream's slots, saves a backup and re-splits the
     * history once.
     */
    fun ensureMigrated(context: Context) {
        if (!DayClock.ready) return
        GoalHistory.sync(context) // before anyone can change the goal, so older days keep this one
        synchronized(lock) {
            val prefs = DayClock.prefs(context)
            if (prefs.getBoolean(KEY_MIGRATED, false)) return
            runCatching {
                settleToday(context)
                bootstrapOnce(context)
                if (hasHistory(context)) saveBackup(context)
                relabel(context)
                writeTodayPrefs(context)
                prefs.edit().putBoolean(KEY_MIGRATED, true).commit()
            }.onFailure { Log.e(TAG, "History re-split failed; retrying on next start", it) }
        }
    }

    /**
     * The setting changed: re-split all history for [dynamic] while the service holds its writes,
     * then reload the service the way an import does. Call off the main thread. Returns the backup
     * file, or null when there was no history to back up. Throws when the re-split failed,
     * after putting the setting back.
     */
    fun switchRule(context: Context, dynamic: Boolean): File? = synchronized(lock) {
        DayClock.setDynamicSetting(context, dynamic)
        if (!DayClock.ready) return null
        val held = hold(context, true)
        var backup: File? = null
        try {
            settleToday(context)
            bootstrapOnce(context)
            if (hasHistory(context)) backup = saveBackup(context)
            relabel(context)
            DayClock.prefs(context).edit().putBoolean(KEY_MIGRATED, true).commit()
        } catch (e: Exception) {
            Log.e(TAG, "History re-split failed", e)
            DayClock.setDynamicSetting(context, !dynamic)
            throw e
        } finally {
            writeTodayPrefs(context)
            reloadService(context, held)
        }
        backup
    }

    /**
     * Hook in BackupImport.finishImport, while the import holds the service: rebuilds the wall log
     * from the imported slots and re-splits them by the rule in force. Returns how to read a
     * date's imported total afterwards.
     */
    fun afterImport(context: Context, imported: (String) -> Int): (String) -> Int {
        if (!DayClock.ready) return imported
        GoalHistory.afterImport(context)
        return runCatching {
            synchronized(lock) {
                DayClock.refresh()
                bootstrap(context)
                relabel(context)
                DayClock.prefs(context).edit().putBoolean(KEY_MIGRATED, true).commit()
            }
            val db = Database.getInstance(context)
            val read: (String) -> Int = { date -> db.getSumSteps(date, date) }
            read
        }.onFailure { Log.e(TAG, "Re-split after import failed", it) }.getOrDefault(imported)
    }

    /** Rebuilds the wall log from upstream's slots and re-splits; for debug tools that write slots directly. */
    fun resync(context: Context) {
        if (!DayClock.ready) return
        synchronized(lock) {
            runCatching {
                bootstrap(context)
                relabel(context)
                writeTodayPrefs(context)
            }.onFailure { Log.e(TAG, "Resync failed", it) }
        }
    }

    /** The user cleared hourly data: the wall log goes with it. */
    fun clearWallLog(context: Context) {
        if (!DayClock.ready) return
        synchronized(lock) {
            WallLog.dropPending()
            runCatching { DayStore.get(context).clearHours() }
            WallLog.reset()
        }
    }

    /**
     * Hook in MotionService.handleStepUpdate, after the closing day [oldLabel] was saved and before
     * [newLabel] loads: stores the new day bounds and re-splits the days in between from the wall
     * log, which moves the steps of the waking hour (counted before the rollover was seen) over.
     */
    fun onRollover(context: Context, oldLabel: String, newLabel: String, now: Long = System.currentTimeMillis()) {
        if (!DayClock.ready) return
        runCatching {
            synchronized(lock) {
                WallLog.flush(context)
                val zone = ZoneId.systemDefault()
                val old = LocalDate.parse(oldLabel)
                val new = LocalDate.parse(newLabel)
                val store = DayStore.get(context)
                if (new <= old) {
                    store.saveDays(listOf(DayBounds(new, DayRule.hourStart(now, zone), null)))
                } else {
                    val days = liveDays(context, old, new, now, zone)
                    resplitDays(context, days, zone)
                    store.saveDays(days)
                }
                DayClock.forgetOpenDay()
            }
            ScreenLog.prune(context, now)
            MidnightResetReceiver.scheduleNextMidnightAlarm(context)
        }.onFailure { Log.w(TAG, "Rollover bookkeeping failed", it) }
    }

    private fun liveDays(context: Context, old: LocalDate, new: LocalDate, now: Long, zone: ZoneId): List<DayBounds> {
        val open = DayStore.get(context).openDay()?.takeIf { it.label == old }
        if (DayClock.active() && open != null) {
            val walked = DayClock.walkFromOpen(context, now, zone)
            if (walked != null && walked.last().label == new) return walked
        }
        val dayStart = AppPreferences.dayStartHour
        val days = ArrayList<DayBounds>()
        var label = old
        while (label <= new) {
            val start = if (label == old && open != null) open.startMs else DayRule.fixedStart(label, dayStart, zone)
            val end = if (label == new) null else DayRule.fixedStart(label.plusDays(1), dayStart, zone)
            days.add(DayBounds(label, start, end))
            label = label.plusDays(1)
        }
        return days
    }

    /** Live re-split of a few [days]: same formula as [DayRewrite.rewrite], through upstream's per-date writes. */
    private fun resplitDays(context: Context, days: List<DayBounds>, zone: ZoneId) {
        val db = Database.getInstance(context)
        val hours = WallLog.stepsFrom(context, days.first().startMs)
        val folded = DayRewrite.fold(hours, days, zone)
        for (day in days) {
            val date = day.label.toString()
            val oldTotal = db.getSumSteps(date, date)
            val oldSlots = db.loadSlots(date)
            val fresh = folded[day.label] ?: IntArray(Database.SLOT_COUNT)
            val total = (oldTotal - oldSlots.sum() + fresh.sum()).coerceAtLeast(0)
            if (total != oldTotal) db.addEntry(date, total)
            if (!fresh.contentEquals(oldSlots)) db.saveSlots(date, fresh, ALL_SLOTS)
        }
    }

    private fun bootstrapOnce(context: Context) {
        val prefs = DayClock.prefs(context)
        if (prefs.getBoolean(KEY_BOOTSTRAPPED, false)) return
        bootstrap(context)
    }

    /** Wall log := upstream's slots, placed by the fixed "day starts at" rule they were recorded under. */
    private fun bootstrap(context: Context) {
        val zone = ZoneId.systemDefault()
        val hours = DayRewrite.bootstrap(Database.getInstance(context).loadSlotsAll(), AppPreferences.dayStartHour, zone)
        WallLog.dropPending()
        DayStore.get(context).replaceHours(hours)
        WallLog.reset()
        DayClock.prefs(context).edit().putBoolean(KEY_BOOTSTRAPPED, true).commit()
    }

    /** Re-splits all history over the days of the rule in force, in one database transaction. */
    internal fun relabel(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val zone = ZoneId.systemDefault()
        WallLog.dropPending()
        val store = DayStore.get(context)
        val hours = store.hours()
        val dayStart = AppPreferences.dayStartHour
        val days = if (DayClock.active()) {
            DayRewrite.dynamicDays(
                hours, nowMs, zone,
                emptyStart = DayRule.at(DayRule.dateOf(nowMs, zone), 0, zone),
                screen = ScreenLog.timelineAll(context),
            )
        } else {
            val first = hours.filterValues { it > 0 }.keys.minOrNull() ?: nowMs
            DayRule.fixedDays(dayStart, minOf(first, nowMs), nowMs, zone)
        }
        val db = Database.getInstance(context)
        val first = db.firstEntry
        val last = db.lastEntry
        val oldTotals = if (first != null && last != null) db.getEntries(first, last).associate { it.date to it.steps } else emptyMap()
        val result = DayRewrite.rewrite(oldTotals, db.loadSlotsAll(), hours, days, zone)
        db.replaceAllFromBackup(result.totals, result.slots, db.loadAdjustAll())
        store.replaceDays(days)
        WallLog.reset()
        DayClock.forgetOpenDay()
    }

    private fun hasHistory(context: Context) = Database.getInstance(context).firstEntry != null

    /** Moves today's count from DataStore (saved more often) into the database before a rewrite reads it. */
    private fun settleToday(context: Context) {
        val date = AppPreferences.date
        if (date.isEmpty()) return
        val db = Database.getInstance(context)
        val steps = AppPreferences.steps
        if (steps > db.getSumSteps(date, date)) db.addEntry(date, steps)
    }

    /** Today's label, count and the base total, the way BackupImport.finishImport leaves them. */
    private fun writeTodayPrefs(context: Context) {
        val today = Util.todayDateString()
        val db = Database.getInstance(context)
        val todaySteps = db.getSumSteps(today, today)
        val total = db.getSumSteps("2000-01-01", "9999-12-31").toLong()
        runBlocking {
            AppPreferences.dataStore.edit { prefs ->
                prefs[AppPreferences.PreferenceKeys.DATE] = today
                prefs[AppPreferences.PreferenceKeys.STEPS] = todaySteps
                prefs[AppPreferences.PreferenceKeys.BASE_TOTAL_STEPS] = (total - todaySteps).coerceAtLeast(0L)
            }
        }
    }

    private fun hold(context: Context, on: Boolean): Boolean {
        if (!MotionService.isRunning) return false
        return runCatching {
            context.startService(
                Intent(context, MotionService::class.java)
                    .setAction(MotionService.ACTION_IMPORT_HOLD)
                    .putExtra(MotionService.EXTRA_IMPORT_HOLD, on),
            )
        }.isSuccess
    }

    /** Hands the service its new day, as BackupImport.finishImport does; this also ends the hold. */
    private fun reloadService(context: Context, held: Boolean) {
        if (!MotionService.isRunning) return
        runCatching {
            context.startService(
                Intent(context, MotionService::class.java).apply {
                    putExtra("FORCE_UPDATE", true)
                    putExtra(MotionService.KEY_STEPS, AppPreferences.steps)
                    putExtra(MotionService.KEY_DATE, AppPreferences.date)
                },
            )
            context.startService(Intent(context, MotionService::class.java).setAction("UPDATE_NOTIFICATION"))
        }.onFailure {
            Log.w(TAG, "Could not reload the service", it)
            if (held) hold(context, false)
        }
    }

    /**
     * Saves a full backup in upstream's format to `files/fork_backups/` and, when the user set an
     * auto-backup folder, there too. Keeps the newest [BACKUPS_KEPT] of these in each place.
     */
    internal fun saveBackup(context: Context): File {
        val name = BACKUP_PREFIX + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".json"
        val dir = File(context.filesDir, BACKUP_DIR).apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { BackupExport.writeFull(context, it) }
        dir.listFiles { f -> f.name.startsWith(BACKUP_PREFIX) && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name }?.drop(BACKUPS_KEPT)?.forEach { it.delete() }
        runCatching { copyToBackupFolder(context, file) }.onFailure { Log.w(TAG, "Could not copy the backup to the backup folder", it) }
        return file
    }

    private fun copyToBackupFolder(context: Context, file: File) {
        val uri = AppPreferences.backupLocationUri ?: return
        val tree = DocumentFile.fromTreeUri(context, uri.toUri()) ?: return
        if (!tree.canWrite()) return
        val doc = tree.createFile("application/json", file.name) ?: return
        context.contentResolver.openOutputStream(doc.uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        tree.listFiles().filter { it.isFile && it.name?.startsWith(BACKUP_PREFIX) == true }
            .sortedByDescending { it.name }.drop(BACKUPS_KEPT).forEach { it.delete() }
    }
}
