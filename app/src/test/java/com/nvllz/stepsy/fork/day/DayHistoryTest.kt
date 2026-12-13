package com.nvllz.stepsy.fork.day

import android.app.Application
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * The history re-split against a real upstream database: 10 days from before hourly tracking,
 * then 28 days of hourly data recorded with a midnight day start, every fifth night out until
 * 05:00 and up again at 13:00.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class DayHistoryTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")
    private lateinit var today: LocalDate
    private lateinit var entries: List<Pair<String, Int>>
    private lateinit var slots: List<Triple<String, Int, Int>>
    private lateinit var nightsOut: List<LocalDate>

    @Before fun setUp() {
        env = DayTestEnv(dayStartHour = 0)
        today = LocalDate.now(zone)
        val hours = sortedMapOf<Long, Int>()
        fun active(date: LocalDate, from: Int, to: Int, steps: Int) {
            for (h in from until to) {
                val ms = DayRule.at(date.plusDays((h / 24).toLong()), h % 24, zone)
                hours[ms] = (hours[ms] ?: 0) + steps
            }
        }
        val first = today.minusDays(30)
        nightsOut = (0 until 28 step 5).map { first.plusDays(it.toLong() + 1) }
        for (i in 0 until 28) {
            val d = first.plusDays(i.toLong())
            val upAt = if (d.minusDays(1) in nightsOut) 13 else 7
            active(d, upAt, 22, 600)
            if (d in nightsOut) active(d, 22, 29, 900)
        }
        // Upstream's fixed midnight rule: each wall hour under its own date.
        slots = hours.map { (ms, steps) -> Triple(DayRule.dateOf(ms, zone).toString(), DayRule.hourOfDay(ms, zone), steps) }
        val totals = sortedMapOf<String, Int>()
        for ((date, _, steps) in slots) totals[date] = (totals[date] ?: 0) + steps
        for (i in 31..40) totals[today.minusDays(i.toLong()).toString()] = 8000
        // A manual edit: 250 steps on a day with hourly data that no slot holds.
        val edited = first.plusDays(10).toString()
        totals[edited] = totals.getValue(edited) + 250
        entries = totals.toList()
        val bySlotDate = LinkedHashMap<String, IntArray>()
        for ((date, h, steps) in slots) bySlotDate.getOrPut(date) { IntArray(24) }[h] = steps
        env.db.clearAllAndInsert(entries, bySlotDate, listOf(Triple(edited, 24 * 60, 250)))
    }

    @After fun tearDown() = env.close()

    private fun history() = env.db.getEntries(env.db.firstEntry, env.db.lastEntry).map { it.date to it.steps }
    private fun slotsNow() = env.db.loadSlotsAll()

    @Test fun firstStartReSplitsNightsOutAndKeepsEverythingElse() {
        val before = history().toMap()
        DayHistory.ensureMigrated(env.ctx)
        val after = history().toMap()

        assertEquals(before.values.sum(), after.values.sum())
        for (i in 31..40) assertEquals(8000, after[today.minusDays(i.toLong()).toString()])
        val night = 7 * 900 - 2 * 900 // 00:00-05:00 after midnight
        for (d in nightsOut) {
            val next = d.plusDays(1).toString()
            assertEquals("evening $d", before.getValue(d.toString()) + night, after[d.toString()])
            assertEquals("morning $next", before.getValue(next) - night, after[next])
            assertEquals((0..4).toList(), slotsNow().filter { it.first == d.toString() && it.second < 5 }.map { it.second })
        }
        val edited = today.minusDays(20).toString()
        assertEquals(before[edited], after[edited])
        assertEquals(listOf(Triple(edited, 24 * 60, 250)), env.db.loadAdjustAll())

        val backups = File(env.ctx.filesDir, DayHistory.BACKUP_DIR).listFiles()!!.filter { it.name.startsWith(DayHistory.BACKUP_PREFIX) }
        assertEquals(1, backups.size)
        val json = JSONObject(backups.single().readText())
        assertEquals("stepsy-backup", json.getString("format"))
        assertEquals(entries.size, json.getJSONArray("history").length())

        // Runs once.
        DayHistory.ensureMigrated(env.ctx)
        assertEquals(after, history().toMap())
    }

    @Test fun switchingOffRestoresFixedDaysAndOnAgainReSplits() {
        DayHistory.ensureMigrated(env.ctx)
        val dynamic = history()
        val dynamicSlots = slotsNow()
        assertNotEquals(entries, dynamic)

        DayHistory.switchRule(env.ctx, dynamic = false)
        assertEquals(entries, history())
        assertEquals(slots.sortedWith(compareBy({ it.first }, { it.second })), slotsNow())

        DayHistory.switchRule(env.ctx, dynamic = true)
        assertEquals(dynamic, history())
        assertEquals(dynamicSlots, slotsNow())
    }

    @Test fun keepsTheNewestThreeBackups() {
        val dir = File(env.ctx.filesDir, DayHistory.BACKUP_DIR).apply { mkdirs() }
        for (i in 1..4) File(dir, "${DayHistory.BACKUP_PREFIX}20000101-00000$i.json").writeText("{}")
        DayHistory.switchRule(env.ctx, dynamic = true)
        val left = dir.listFiles()!!.map { it.name }.sorted()
        assertEquals(3, left.size)
        assertTrue(left.none { it.endsWith("000001.json") || it.endsWith("000002.json") })
    }
}
