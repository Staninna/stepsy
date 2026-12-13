package com.nvllz.stepsy.fork.day

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * The re-split after importing a month of recorded steps: 15 days from before hourly tracking,
 * then 15 days of hourly data under a midnight day start, with real late nights in them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class DayRecordedMonthTest {
    private lateinit var env: DayTestEnv
    private val zone = ZoneId.of("Europe/Amsterdam")

    @Before fun setUp() {
        env = DayTestEnv(dayStartHour = 0)
        val slots = Recorded.slots.mapValues { (_, pairs) ->
            IntArray(24).also { for (i in pairs.indices step 2) it[pairs[i]] = pairs[i + 1] }
        }
        env.db.clearAllAndInsert(Recorded.history, LinkedHashMap(slots), emptyList())
    }

    @After fun tearDown() = env.close()

    @Test fun importReSplitsLateNightsAndKeepsOlderDays() {
        val read = DayHistory.afterImport(env.ctx) { 0 }
        val after = env.db.getEntries(env.db.firstEntry, env.db.lastEntry).associate { it.date to it.steps }

        assertEquals(Recorded.history.sumOf { it.second }, after.values.sum())
        for ((date, steps) in Recorded.history.filter { it.first < "2026-11-29" }) assertEquals(date, steps, after[date])
        for ((date, steps) in expected) {
            assertEquals(date, steps, after[date])
            assertEquals(date, steps, read(date))
        }

        val store = DayStore.get(env.ctx)
        val sat = LocalDate.of(2026, 12, 5)
        // Out until 04:00, up again at 14:00 Sunday.
        assertEquals(DayBounds(sat, at(sat, 12), at(sat.plusDays(1), 14), DaySignal.STEPS), store.day(sat))
        // Asleep after 02:00 Friday, but no hour reached 100 steps before 16:00: the fallback.
        val thu = LocalDate.of(2026, 12, 10)
        assertEquals(DayBounds(thu, at(thu, 10), at(thu.plusDays(1), 16), DaySignal.STEPS), store.day(thu))
        assertEquals(DaySignal.CUTOFF, store.day(thu.plusDays(1))?.startBy)
    }

    private fun at(date: LocalDate, hour: Int) = DayRule.at(date, hour, zone)

    /** Daily totals after the re-split for the days with hourly data. */
    private val expected = listOf(
        "2026-11-29" to 16657,
        "2026-11-30" to 14336,
        "2026-12-01" to 12261,
        "2026-12-02" to 12873,
        "2026-12-03" to 11597,
        "2026-12-04" to 12783,
        "2026-12-05" to 14934,
        "2026-12-06" to 15792,
        "2026-12-07" to 13069,
        "2026-12-08" to 8536,
        "2026-12-09" to 15455,
        "2026-12-10" to 9673,
        "2026-12-11" to 6816,
        "2026-12-12" to 18024,
        "2026-12-13" to 1243,
    )

    private object Recorded {
        val history = listOf(
            "2026-11-14" to 2281,
            "2026-11-15" to 17727,
            "2026-11-16" to 8537,
            "2026-11-17" to 7697,
            "2026-11-18" to 14911,
            "2026-11-19" to 13713,
            "2026-11-20" to 8226,
            "2026-11-21" to 16883,
            "2026-11-22" to 19164,
            "2026-11-23" to 14548,
            "2026-11-24" to 14987,
            "2026-11-25" to 11224,
            "2026-11-26" to 17439,
            "2026-11-27" to 17754,
            "2026-11-28" to 14088,
            "2026-11-29" to 14947,
            "2026-11-30" to 15784,
            "2026-12-01" to 7494,
            "2026-12-02" to 17782,
            "2026-12-03" to 11405,
            "2026-12-04" to 8370,
            "2026-12-05" to 12194,
            "2026-12-06" to 23243,
            "2026-12-07" to 12973,
            "2026-12-08" to 8608,
            "2026-12-09" to 15387,
            "2026-12-10" to 9276,
            "2026-12-11" to 7283,
            "2026-12-12" to 17857,
            "2026-12-13" to 1446,
        )
        /** Date to (hour, steps) pairs, flattened. */
        val slots = mapOf(
            "2026-11-29" to intArrayOf(10, 20, 11, 1194, 12, 287, 13, 183, 14, 741, 15, 358, 16, 618, 17, 987, 18, 558, 19, 1869, 20, 2627, 21, 48, 22, 215, 23, 5238),
            "2026-11-30" to intArrayOf(0, 1535, 1, 71, 8, 18, 9, 86, 10, 1755, 11, 674, 12, 206, 13, 98, 14, 170, 15, 333, 16, 39, 17, 755, 18, 1733, 19, 572, 20, 3217, 21, 4159, 22, 240, 23, 123),
            "2026-12-01" to intArrayOf(0, 224, 1, 27, 8, 11, 9, 973, 10, 92, 11, 177, 12, 349, 13, 310, 14, 194, 15, 66, 16, 193, 17, 1218, 18, 711, 19, 1662, 20, 629, 23, 655),
            "2026-12-02" to intArrayOf(0, 4855, 1, 72, 2, 5, 10, 97, 11, 1703, 12, 1192, 13, 45, 14, 1572, 15, 77, 16, 100, 17, 1857, 18, 698, 19, 5268, 20, 46, 21, 195),
            "2026-12-03" to intArrayOf(0, 58, 1, 12, 9, 50, 10, 108, 11, 653, 12, 320, 13, 180, 14, 402, 15, 213, 17, 658, 18, 1711, 19, 39, 20, 328, 21, 5019, 22, 1510, 23, 144),
            "2026-12-04" to intArrayOf(0, 182, 1, 67, 2, 25, 8, 38, 11, 167, 12, 2163, 13, 276, 14, 180, 15, 59, 16, 211, 17, 25, 18, 842, 19, 415, 20, 2316, 21, 419, 22, 568, 23, 417),
            "2026-12-05" to intArrayOf(0, 3232, 1, 1438, 2, 39, 3, 6, 10, 3, 11, 7, 12, 1014, 13, 175, 14, 648, 15, 315, 16, 92, 17, 649, 18, 311, 19, 89, 20, 321, 21, 486, 22, 1071, 23, 2298),
            "2026-12-06" to intArrayOf(0, 2693, 1, 1576, 2, 201, 3, 1515, 4, 1458, 12, 9, 13, 13, 14, 2007, 15, 568, 16, 2555, 17, 573, 18, 3334, 19, 5278, 20, 1258, 21, 33, 22, 171),
            "2026-12-07" to intArrayOf(1, 2, 3, 2, 8, 10, 9, 232, 10, 1016, 11, 79, 12, 144, 13, 125, 14, 351, 15, 505, 16, 100, 17, 531, 18, 2023, 19, 1515, 20, 4896, 21, 106, 23, 1336),
            "2026-12-08" to intArrayOf(0, 84, 10, 26, 11, 356, 12, 185, 13, 251, 15, 185, 16, 263, 17, 76, 18, 713, 19, 628, 20, 248, 21, 5330, 22, 27, 23, 236),
            "2026-12-09" to intArrayOf(0, 38, 9, 249, 10, 394, 11, 172, 12, 17, 13, 159, 14, 166, 15, 254, 17, 407, 18, 2491, 19, 5842, 20, 1300, 21, 44, 22, 3239, 23, 615),
            "2026-12-10" to intArrayOf(0, 46, 1, 40, 9, 20, 10, 756, 11, 137, 12, 195, 13, 41, 14, 1007, 15, 595, 16, 173, 17, 143, 18, 1639, 19, 80, 20, 3602, 21, 153, 22, 33, 23, 616),
            "2026-12-11" to intArrayOf(0, 230, 1, 13, 8, 6, 10, 15, 11, 40, 12, 11, 13, 88, 14, 28, 15, 72, 16, 278, 17, 405, 18, 1248, 19, 2913, 20, 1869, 21, 4, 22, 40, 23, 23),
            "2026-12-12" to intArrayOf(0, 1, 1, 35, 10, 847, 11, 599, 12, 747, 13, 2197, 14, 1787, 15, 345, 16, 46, 17, 126, 18, 724, 19, 3182, 20, 837, 21, 6043, 22, 275, 23, 54),
            "2026-12-13" to intArrayOf(0, 79, 1, 49, 9, 46, 11, 29, 12, 1243),
        )
    }
}
