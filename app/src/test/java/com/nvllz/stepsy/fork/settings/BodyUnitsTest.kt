package com.nvllz.stepsy.fork.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyUnitsTest {
    @Test fun feetInchesRoundTrip() {
        assertEquals(5 to 9, BodyUnits.feetInches(175))
        assertEquals(175, BodyUnits.imperialHeightToCm("5", "9"))
    }

    @Test fun imperialHeightRange() {
        assertTrue(BodyUnits.imperialHeightValid("1", "0"))
        assertTrue(BodyUnits.imperialHeightValid("8", "2"))
        assertFalse(BodyUnits.imperialHeightValid("8", "3"))
        assertFalse(BodyUnits.imperialHeightValid("", "11"))
    }

    @Test fun metricHeightAndWeight() {
        assertTrue(BodyUnits.metricHeightValid("250"))
        assertFalse(BodyUnits.metricHeightValid("0"))
        assertFalse(BodyUnits.metricHeightValid("abc"))
        assertTrue(BodyUnits.weightValid("1100", imperial = true))
        assertFalse(BodyUnits.weightValid("501", imperial = false))
    }

    @Test fun stepLength() {
        assertTrue(BodyUnits.stepLengthValid("", imperial = false))
        assertNull(BodyUnits.stepLengthToCm(" ", imperial = false))
        assertEquals(72.5f, BodyUnits.stepLengthToCm("72,5", imperial = false)!!, 0.001f)
        assertEquals(25.4f, BodyUnits.stepLengthToCm("10", imperial = true)!!, 0.001f)
        assertFalse(BodyUnits.stepLengthValid("151", imperial = false))
        assertFalse(BodyUnits.stepLengthValid("61", imperial = true))
    }
}
