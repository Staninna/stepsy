package com.nvllz.stepsy.fork.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The ring widget's progress indicator, drawn the way Material 3 Expressive draws a wavy circular
 * progress indicator: a wavy arc for the progress, a flat track for the rest, a gap between them,
 * round caps. Both parts come out white so the widget can tint them per day/night mode.
 */
internal object ForkRing {

    private const val PROGRESS_STEPS = 400

    private class Cached(val key: List<Any>, val bitmap: Bitmap)

    @Volatile private var trackCache: Cached? = null
    @Volatile private var progressCache: Cached? = null

    private fun geometry(sizePx: Int, strokePx: Float): Triple<Float, Float, Float> {
        val amplitude = strokePx * 0.25f
        val radius = sizePx / 2f - strokePx / 2f - amplitude
        return Triple(sizePx / 2f, radius, amplitude)
    }

    private fun quantize(progress: Float) = (progress.coerceIn(0f, 1f) * PROGRESS_STEPS).roundToInt()

    /** Angle in degrees between the end of the progress arc and the start of the track. */
    private fun gapDegrees(radius: Float, strokePx: Float): Float =
        Math.toDegrees(((strokePx * 1.4f) / radius).toDouble()).toFloat()

    private fun paint(strokePx: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFFFFFFFF.toInt()
    }

    fun track(sizePx: Int, strokePx: Float, progress: Float): Bitmap {
        val step = quantize(progress)
        val key = listOf(sizePx, strokePx, step)
        trackCache?.let { if (it.key == key) return it.bitmap }

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (center, radius, _) = geometry(sizePx, strokePx)
        val rect = RectF(center - radius, center - radius, center + radius, center + radius)
        val sweep = step * 360f / PROGRESS_STEPS
        val gap = gapDegrees(radius, strokePx)
        when {
            step == 0 -> canvas.drawArc(rect, 0f, 360f, false, paint(strokePx))
            sweep + 2 * gap < 360f ->
                canvas.drawArc(rect, -90f + sweep + gap, 360f - sweep - 2 * gap, false, paint(strokePx))
        }
        trackCache = Cached(key, bitmap)
        return bitmap
    }

    fun progress(sizePx: Int, strokePx: Float, progress: Float): Bitmap {
        val step = quantize(progress)
        val key = listOf(sizePx, strokePx, step)
        progressCache?.let { if (it.key == key) return it.bitmap }

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        if (step > 0) {
            val canvas = Canvas(bitmap)
            val (center, radius, amplitude) = geometry(sizePx, strokePx)
            val waves = (2 * PI * radius / (strokePx * 4.2f)).roundToInt().coerceAtLeast(6)
            val full = step >= PROGRESS_STEPS
            // A full ring closes on itself; a partial one keeps the gap's worth clear before the start.
            val sweepRad = if (full) 2 * PI else step.toDouble() / PROGRESS_STEPS * 2 * PI
            val points = (sweepRad * radius / 1.5).toInt().coerceAtLeast(2)
            val path = Path()
            for (i in 0..points) {
                val t = sweepRad * i / points
                val r = radius + amplitude * sin(waves * t).toFloat()
                val a = t - PI / 2
                val x = center + r * cos(a).toFloat()
                val y = center + r * sin(a).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            if (full) path.close()
            canvas.drawPath(path, paint(strokePx))
        }
        progressCache = Cached(key, bitmap)
        return bitmap
    }
}
