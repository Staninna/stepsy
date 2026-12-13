package com.nvllz.stepsy.fork.trends

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class StatsFormatTest {
    private val us = Locale.US

    @Test fun compactKeepsBarLabelsShort() {
        assertEquals("950", StatsFormat.compact(950, us))
        assertEquals("9.5k", StatsFormat.compact(9_480, us))
        assertEquals("10k", StatsFormat.compact(10_000, us))
        assertEquals("123k", StatsFormat.compact(123_456, us))
        assertEquals("1.2M", StatsFormat.compact(1_234_567, us))
    }

    @Test fun compactFollowsTheLocaleDecimalSign() {
        assertEquals("9,5k", StatsFormat.compact(9_480, Locale.GERMANY))
    }

    @Test fun signedPercent() {
        assertEquals("+12%", StatsFormat.signedPercent(12, us))
        assertEquals("-8%", StatsFormat.signedPercent(-8, us))
    }

    @Test fun decimalDropsFractionAboveHundred() {
        assertEquals("64.0", StatsFormat.decimal(64.0, us))
        assertEquals("2,700", StatsFormat.decimal(2_700.4, us))
    }

    @Test fun hourLabels() {
        assertEquals("17:00", StatsFormat.hour(17, is24 = true, locale = us))
        assertEquals("5 PM", StatsFormat.hour(17, is24 = false, locale = us))
        assertEquals("00:00", StatsFormat.hour(24, is24 = true, locale = us))
    }
}
