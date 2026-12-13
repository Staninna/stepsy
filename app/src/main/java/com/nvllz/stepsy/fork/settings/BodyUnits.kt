package com.nvllz.stepsy.fork.settings

import com.nvllz.stepsy.util.Util
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Conversions behind the height, weight and step length inputs. Same ranges and rounding as
 * upstream's settings dialogs, so the stored values don't change.
 */
object BodyUnits {
    /** Height in cm as whole feet and inches. */
    fun feetInches(cm: Int): Pair<Int, Int> {
        val total = (cm / Util.CM_PER_INCH).roundToInt()
        return total / 12 to total % 12
    }

    fun imperialHeightValid(feet: String, inches: String): Boolean =
        totalInches(feet, inches) in 12..98

    fun imperialHeightToCm(feet: String, inches: String): Int =
        (totalInches(feet, inches) * Util.CM_PER_INCH).roundToInt().coerceIn(1, 250)

    private fun totalInches(feet: String, inches: String): Int =
        (feet.toIntOrNull() ?: 0) * 12 + (inches.toIntOrNull() ?: 0)

    fun metricHeightValid(input: String): Boolean = (input.toIntOrNull() ?: 0) in 1..250

    fun weightValid(input: String, imperial: Boolean): Boolean {
        val v = input.toIntOrNull() ?: return false
        return if (imperial) v in 1..1100 else v in 1..500
    }

    /** Blank means "go back to the estimate from height". */
    fun stepLengthValid(input: String, imperial: Boolean): Boolean {
        if (input.isBlank()) return true
        val parsed = input.replace(',', '.').toFloatOrNull() ?: return false
        return parsed in (if (imperial) 0.5f..60f else 1f..150f)
    }

    /** The step length to store in cm, or null to clear it. */
    fun stepLengthToCm(input: String, imperial: Boolean): Float? {
        if (input.isBlank()) return null
        return input.replace(',', '.').toFloat() * if (imperial) Util.CM_PER_INCH else 1f
    }

    fun stepLengthInitial(cm: Float, imperial: Boolean): String =
        twoDecimals(if (imperial) cm / Util.CM_PER_INCH else cm)

    fun twoDecimals(value: Float): String = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 2
        isGroupingUsed = false
    }.format(value.toDouble())
}
