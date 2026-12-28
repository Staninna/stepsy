package com.nvllz.stepsy.fork.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.nvllz.stepsy.R
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Builds a widget's RemoteViews, applies them the way a launcher does and draws the result on a
 * wallpaper-like backdrop to app/build/fork-screenshots/widget-<name>-<light|dark>.png.
 */
internal object WidgetRender {

    fun context(dark: Boolean): Context = ForkWidgetColors.configured(RuntimeEnvironment.getApplication(), dark)

    fun sample(context: Context, steps: Int = 8432, goal: Int = 10_000, paused: Boolean = false) = ForkWidgetContent(
        steps = steps,
        distance = context.getString(R.string.distance_today, steps * 0.000723f, "km"),
        goal = goal,
        paused = paused,
        week = listOf(10_400, 3_200, 12_800, 0, 9_100, 11_050, steps).mapIndexed { i, n -> ForkWidgetDay(java.time.LocalDate.of(2026, 12, 6 + i), n, goal) },
    )

    /** The ring at the sizes a launcher gives it: a square, three by two, four by two, five by two and a tall one; then every widget paused. */
    fun rings(dark: Boolean, base: WidgetConfigValues) {
        val context = context(dark)
        val ring = WidgetConfigType.RING
        write(
            "ring-sizes", dark, context,
            listOf(ForkWidgetSize(150f, 190f), ForkWidgetSize(215f, 190f), ForkWidgetSize(290f, 190f), ForkWidgetSize(370f, 190f), ForkWidgetSize(290f, 420f))
                .map { widget(context, ring, base, size = it) } +
                widget(context, ring, base.copy(textScale = 150), sample(context, steps = 11_900, paused = true), ForkWidgetSize(290f, 190f)) +
                widget(context, ring, base, sample(context, goal = 0), ForkWidgetSize(290f, 190f)),
        )
        write("paused", dark, context, WidgetConfigType.entries.map { widget(context, it, base, sample(context, paused = true)) })
    }

    /** One widget, applied and laid out at [size], as a View. */
    fun widget(
        context: Context,
        type: WidgetConfigType,
        values: WidgetConfigValues,
        content: ForkWidgetContent = sample(context),
        size: ForkWidgetSize = ForkWidgetSize.of(type),
    ): View {
        val parent = FrameLayout(context)
        val view = ForkWidgets.build(context, type, content, values, size).apply(context, parent)
        val d = context.resources.displayMetrics.density
        view.layoutParams = LinearLayout.LayoutParams((size.width * d).toInt(), (size.height * d).toInt()).apply {
            val m = (12 * d).toInt()
            setMargins(m, m, m, m)
        }
        return view
    }

    /** Lays [views] out in a row on a backdrop and writes the PNG. */
    fun write(name: String, dark: Boolean, context: Context, views: List<View>) {
        val d = context.resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (dark) intArrayOf(0xFF1F2A3A.toInt(), 0xFF3A2440.toInt()) else intArrayOf(0xFF9CC3E6.toInt(), 0xFFE7B9C9.toInt()),
            )
            views.forEach { addView(it) }
        }
        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        row.measure(spec, spec)
        row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        val bitmap = Bitmap.createBitmap(row.measuredWidth, row.measuredHeight, Bitmap.Config.ARGB_8888)
        row.draw(Canvas(bitmap))
        val dir = File("build/fork-screenshots").apply { mkdirs() }
        File(dir, "widget-$name-${if (dark) "dark" else "light"}.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    fun single(name: String, type: WidgetConfigType, values: WidgetConfigValues, dark: Boolean) {
        val context = context(dark)
        write(name, dark, context, listOf(widget(context, type, values)))
    }

    /** The static widget picker previews (previewLayout in the widget info XML). */
    fun pickerPreviews(dark: Boolean) {
        val context = context(dark)
        val d = context.resources.displayMetrics.density
        val layouts = mapOf(
            WidgetConfigType.ICON to R.layout.fork_widget_icon_preview,
            WidgetConfigType.COMPACT to R.layout.fork_widget_compact_preview,
            WidgetConfigType.PLAIN to R.layout.fork_widget_plain_preview,
            WidgetConfigType.RING to R.layout.fork_widget_ring_preview,
        )
        val views = layouts.map { (type, layout) ->
            val size = ForkWidgetSize.of(type)
            android.view.LayoutInflater.from(context).inflate(layout, FrameLayout(context), false).apply {
                layoutParams = LinearLayout.LayoutParams((size.width * d).toInt(), (size.height * d).toInt()).apply {
                    val m = (12 * d).toInt()
                    setMargins(m, m, m, m)
                }
            }
        }
        write("picker", dark, context, views)
    }

    /** Extra states on one sheet: goal reached, no goal, low opacity, large text, short format, hidden lines. */
    fun variants(name: String, dark: Boolean, base: WidgetConfigValues) {
        val context = context(dark)
        val ring = WidgetConfigType.RING
        write(
            name, dark, context,
            listOf(
                widget(context, ring, base.copy(reachedColor = com.nvllz.stepsy.ui.widgetconfig.WidgetReachedColor.GREEN), sample(context, steps = 11_250)),
                widget(context, ring, base, sample(context, steps = 3_120, goal = 0)),
                widget(context, ring, base.copy(opacity = 40, textScale = 130), sample(context, steps = 600)),
                widget(context, WidgetConfigType.ICON, base.copy(textScale = 150, stepCountFormat = com.nvllz.stepsy.ui.widgetconfig.WidgetStepCountFormat.SHORT), sample(context, steps = 12_345)),
                widget(context, WidgetConfigType.COMPACT, base.copy(showDistance = false, opacity = 60)),
                widget(context, WidgetConfigType.PLAIN, base.copy(textScale = 70)),
                // One home screen square.
                widget(context, WidgetConfigType.COMPACT, base, sample(context, steps = 12_345), size = ForkWidgetSize(60f, 80f)),
            ),
        )
    }
}
