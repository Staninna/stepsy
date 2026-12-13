package com.nvllz.stepsy.fork.settings

import android.app.Application
import android.net.Uri
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.BackupExport
import com.nvllz.stepsy.util.BackupImport
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Users move to the fork by exporting a backup in upstream Stepsy and importing it here. This
 * builds a file in upstream's export format (BackupExport.writeFull) and runs upstream's importer
 * on it against a real database and DataStore.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class BackupImportTest {
    private lateinit var ctx: Application

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        AppPreferences.init(ctx)
        Util.init(ctx)
        Util.refreshDayStartCache()
    }

    @After fun tearDown() {
        // Database is a process-wide singleton; drop it so later tests get a fresh one.
        Database::class.java.getDeclaredField("instance").apply { isAccessible = true }.let { field ->
            (field.get(null) as? Database)?.close()
            field.set(null, null)
        }
    }

    private fun upstreamBackup(today: String): String = """
        {
          "format": "stepsy-backup",
          "version": 1,
          "created": "2026-12-01T08:00:00+01:00",
          "app": {"name": "2.0.0", "code": 21},
          "history": [["2026-11-28", 8412], ["2026-11-29", 12093], ["2026-11-30", 0], ["$today", 4321]],
          "hourly": {
            "slotMinutes": 60,
            "slots": [
              ["2026-11-28", [[8, 1200], [12, 3000], [18, 4212]]],
              ["$today", [[7, 321], [9, 4000]]]
            ],
            "adjust": [
              ["2026-11-29", [[600, 500], [1439, -20]]]
            ]
          },
          "settings": [
            {"key": "daily_goal_target", "type": "int", "value": 12345},
            {"key": "theme", "type": "string", "value": "dark"},
            {"key": "unit_system", "type": "string", "value": "imperial"},
            {"key": "height", "type": "string", "value": "182"},
            {"key": "step_length", "type": "float", "value": 78.5},
            {"key": "hourly_breakdown", "type": "bool", "value": false},
            {"key": "encouraging_thresholds", "type": "stringset", "value": ["40", "80"]},
            {"key": "STEPS", "type": "int", "value": 99999}
          ]
        }
    """.trimIndent()

    @Test fun restoresUpstreamBackup() {
        val today = Util.todayDateString()
        val file = File(ctx.cacheDir, "stepsy_upstream.json").apply { writeText(upstreamBackup(today)) }
        val uri = Uri.fromFile(file)

        assertEquals(BackupImport.Format.FULL, BackupImport.detectFormat(ctx, uri))
        val result = BackupImport.importAndClear(ctx, uri, repushService = false)
        assertTrue("import result was $result", result is BackupImport.Result.Imported)
        result as BackupImport.Result.Imported
        assertEquals(4, result.rows)
        assertEquals(0, result.failed)
        assertEquals(4321, result.todaySteps)

        val db = Database.getInstance(ctx)
        assertEquals(
            listOf("2026-11-28" to 8412, "2026-11-29" to 12093, "2026-11-30" to 0, today to 4321),
            db.getEntries(db.firstEntry, db.lastEntry).map { it.date to it.steps },
        )
        assertEquals(
            listOf(Triple("2026-11-28", 8, 1200), Triple("2026-11-28", 12, 3000), Triple("2026-11-28", 18, 4212),
                Triple(today, 7, 321), Triple(today, 9, 4000)).sortedWith(compareBy({ it.first }, { it.second })),
            db.loadSlotsAll().sortedWith(compareBy({ it.first }, { it.second })),
        )
        assertEquals(
            listOf(Triple("2026-11-29", 600, 500), Triple("2026-11-29", 1439, -20)),
            db.loadAdjustAll().sortedBy { it.second },
        )

        assertEquals(12345, AppPreferences.dailyGoalTarget)
        assertEquals("dark", AppPreferences.theme)
        assertEquals(Util.UnitSystem.IMPERIAL, AppPreferences.unitSystem)
        assertEquals(182, AppPreferences.height)
        assertEquals(78.5f, AppPreferences.stepLength, 0.001f)
        assertEquals(false, AppPreferences.hourlyBreakdown)
        assertEquals(setOf(40, 80), AppPreferences.encouragingThresholds)
        // Excluded keys in a backup are ignored; today's count comes from the history row.
        assertEquals(4321, AppPreferences.steps)

        // And the fork exports it back in the same shape, so the move works in both directions.
        val out = ByteArrayOutputStream()
        BackupExport.writeFull(ctx, out)
        val json = JSONObject(out.toString(Charsets.UTF_8.name()))
        assertEquals("stepsy-backup", json.getString("format"))
        assertEquals(4, json.getJSONArray("history").length())
        assertEquals(12093, json.getJSONArray("history").getJSONArray(1).getInt(1))
        assertEquals(2, json.getJSONObject("hourly").getJSONArray("slots").length())
    }
}
