package com.nvllz.stepsy.fork.trends

import androidx.compose.runtime.saveable.SaverScope
import com.nvllz.stepsy.util.ReportKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TrendsHolderTest {
    private fun roundTrip(holder: TrendsHolder): TrendsHolder =
        TrendsHolder.Saver.restore(with(TrendsHolder.Saver) { SaverScope { true }.save(holder) }!!)!!

    @Test fun theDefaultPeriodSurvives() = roundTrip(TrendsHolder()).run {
        assertEquals(ReportKind.WEEK, kind)
        assertNull(start)
        assertNull(end)
    }

    @Test fun aChosenRangeSurvives() {
        val from = LocalDate.of(2026, 11, 3)
        val holder = TrendsHolder().apply { choose(ReportKind.CUSTOM, from, from.plusDays(20)) }
        roundTrip(holder).run {
            assertEquals(ReportKind.CUSTOM, kind)
            assertEquals(from, start)
            assertEquals(from.plusDays(20), end)
        }
    }

    @Test fun openingAMonthForgetsTheRange() {
        val holder = TrendsHolder().apply { choose(ReportKind.CUSTOM, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1)) }
        holder.open(ReportKind.MONTH, LocalDate.of(2025, 7, 14))
        assertEquals(ReportKind.MONTH, holder.kind)
        assertEquals(LocalDate.of(2025, 7, 14), holder.start)
        assertNull(holder.end)
    }
}
