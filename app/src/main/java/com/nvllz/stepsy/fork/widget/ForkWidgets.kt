package com.nvllz.stepsy.fork.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.nvllz.stepsy.R
import com.nvllz.stepsy.ui.MainActivity
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import com.nvllz.stepsy.ui.widgetconfig.WidgetPrefs
import com.nvllz.stepsy.ui.widgetconfig.WidgetReachedColor
import com.nvllz.stepsy.ui.widgetconfig.WidgetStepCountFormat
import com.nvllz.stepsy.ui.widgetconfig.WidgetThemeMode
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Util
import java.text.NumberFormat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What a widget shows: today's steps, the distance line and the daily goal (0 = no goal). */
data class ForkWidgetContent(val steps: Int, val distance: String, val goal: Int) {
    companion object {
        /** Live values from upstream's preferences. */
        fun current(context: Context, steps: Int, type: WidgetConfigType) = ForkWidgetContent(
            steps = steps,
            distance = context.getString(R.string.distance_today, Util.stepsToDistance(steps), Util.distanceUnit()),
            goal = if (type == WidgetConfigType.RING) AppPreferences.dailyGoalTarget else 0,
        )
    }
}

/**
 * The widget's size in dp as the launcher reports it. [width] and [height] are the smaller size of
 * the two orientations and set the text size; the large pair sets the ring bitmap's size, so the
 * launcher only ever scales it down.
 */
data class ForkWidgetSize(val width: Float, val height: Float, val largeWidth: Float = width, val largeHeight: Float = height) {
    companion object {
        fun of(type: WidgetConfigType): ForkWidgetSize = when (type) {
            WidgetConfigType.ICON, WidgetConfigType.PLAIN -> ForkWidgetSize(220f, 96f)
            WidgetConfigType.COMPACT -> ForkWidgetSize(110f, 96f)
            WidgetConfigType.RING -> ForkWidgetSize(170f, 170f)
        }

        fun from(options: Bundle?, type: WidgetConfigType): ForkWidgetSize {
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) ?: 0
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
            if (minW <= 0 || minH <= 0) return of(type)
            // Portrait shows minWidth x maxHeight, landscape maxWidth x minHeight.
            return ForkWidgetSize(
                width = minW.toFloat(),
                height = min(minH, maxH.takeIf { it > 0 } ?: minH).toFloat(),
                largeWidth = max(minW, maxW).toFloat(),
                largeHeight = max(minH, maxH).toFloat(),
            )
        }
    }
}

/** Day and night variants of one color. The launcher picks one at apply time on Android 12+. */
internal class Tone(val day: Int, val night: Int) {
    fun blend(other: Tone, ratio: Float) = Tone(
        ColorUtils.blendARGB(day, other.day, ratio),
        ColorUtils.blendARGB(night, other.night, ratio),
    )
}

/** Resolves the widget's color roles for its theme mode and dynamic-colors setting. */
internal class ForkWidgetColors(context: Context, private val values: WidgetConfigValues) {
    private val dynamic = values.useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    private val day = configured(context, night = false)
    private val night = configured(context, night = true)

    fun tone(@ColorRes res: Int): Tone {
        val d = ContextCompat.getColor(day, res)
        val n = ContextCompat.getColor(night, res)
        return when (values.themeMode) {
            WidgetThemeMode.LIGHT -> Tone(d, d)
            WidgetThemeMode.DARK -> Tone(n, n)
            WidgetThemeMode.SYSTEM -> Tone(d, n)
        }
    }

    private fun role(@ColorRes dynamicRes: Int, @ColorRes fixedRes: Int) = tone(if (dynamic) dynamicRes else fixedRes)

    val surface get() = role(R.color.fork_widget_dynamic_surface, R.color.fork_widget_fixed_surface)
    val onSurface get() = role(R.color.fork_widget_dynamic_on_surface, R.color.fork_widget_fixed_on_surface)
    val onSurfaceVariant get() = role(R.color.fork_widget_dynamic_on_surface_variant, R.color.fork_widget_fixed_on_surface_variant)
    val primary get() = role(R.color.fork_widget_dynamic_primary, R.color.fork_widget_fixed_primary)
    val primaryContainer get() = role(R.color.fork_widget_dynamic_primary_container, R.color.fork_widget_fixed_primary_container)
    val onPrimaryContainer get() = role(R.color.fork_widget_dynamic_on_primary_container, R.color.fork_widget_fixed_on_primary_container)
    val track get() = role(R.color.fork_widget_dynamic_track, R.color.fork_widget_fixed_track)

    companion object {
        fun configured(context: Context, night: Boolean): Context {
            val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            val current = context.resources.configuration
            if (current.uiMode and Configuration.UI_MODE_NIGHT_MASK == mode) return context
            val config = Configuration(current)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
            return context.createConfigurationContext(config)
        }
    }
}

/** Widget prefs with the fork's defaults: a widget nobody configured yet follows the wallpaper. */
internal object ForkWidgetPrefs {
    fun load(context: Context, appWidgetId: Int, type: WidgetConfigType): WidgetConfigValues =
        withForkDefaults(context, appWidgetId, WidgetPrefs(context, appWidgetId).load(type.defaultStepCountFormat))

    fun withForkDefaults(context: Context, appWidgetId: Int, values: WidgetConfigValues): WidgetConfigValues {
        // Same file name WidgetPrefs uses.
        val stored = context.getSharedPreferences("widget_prefs_$appWidgetId", Context.MODE_PRIVATE)
            .contains(WidgetPrefs.KEY_DYNAMIC_COLORS)
        return if (stored) values else values.copy(useDynamicColors = true)
    }
}

/** Builds and pushes the fork's widget designs. The four upstream providers hand off here. */
object ForkWidgets {

    /** Hook target for each provider's updateWidget. Always handles the update; returns true. */
    @JvmStatic
    fun update(context: Context, appWidgetId: Int, steps: Int, type: WidgetConfigType): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val values = ForkWidgetPrefs.load(context, appWidgetId, type)
        val size = ForkWidgetSize.from(manager.getAppWidgetOptions(appWidgetId), type)
        val views = build(context, type, ForkWidgetContent.current(context, steps, type), values, size)
        val open = PendingIntent.getActivity(
            context, appWidgetId, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(android.R.id.background, open)
        manager.updateAppWidget(appWidgetId, views)
        return true
    }

    fun build(
        context: Context,
        type: WidgetConfigType,
        content: ForkWidgetContent,
        values: WidgetConfigValues,
        size: ForkWidgetSize = ForkWidgetSize.of(type),
    ): RemoteViews {
        val colors = ForkWidgetColors(context, values)
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val scale = values.textScale / 100f
        val views = RemoteViews(
            context.packageName,
            when (type) {
                WidgetConfigType.ICON -> R.layout.fork_widget_icon
                WidgetConfigType.COMPACT -> R.layout.fork_widget_compact
                WidgetConfigType.PLAIN -> R.layout.fork_widget_plain
                WidgetConfigType.RING -> R.layout.fork_widget_ring
            },
        )
        val paint = Painter(views, night)

        val background = if (type == WidgetConfigType.COMPACT) colors.primaryContainer else colors.surface
        paint.color(R.id.fork_widget_bg, "setColorFilter", background)
        views.setInt(R.id.fork_widget_bg, "setImageAlpha", (255 * values.opacity / 100f).roundToInt().coerceIn(0, 255))

        val stepsText = values.stepCountFormat.format(context, content.steps)
        when (type) {
            WidgetConfigType.ICON -> {
                views.setTextViewText(R.id.fork_widget_steps, stepsText)
                views.setTextViewText(R.id.fork_widget_detail, content.distance)
                views.setViewVisibility(R.id.fork_widget_steps, visible(values.showSteps))
                views.setViewVisibility(R.id.fork_widget_detail, visible(values.showDistance))
                paint.color(R.id.fork_widget_steps, "setTextColor", colors.onSurface)
                paint.color(R.id.fork_widget_detail, "setTextColor", colors.onSurfaceVariant)
                paint.color(R.id.fork_widget_badge_shape, "setColorFilter", colors.primaryContainer)
                paint.color(R.id.fork_widget_badge_icon, "setColorFilter", colors.onPrimaryContainer)
                val density = context.resources.displayMetrics.density
                val badge = (48f * scale * density).roundToInt()
                views.setInt(R.id.fork_widget_badge_shape, "setMaxWidth", badge)
                views.setInt(R.id.fork_widget_badge_shape, "setMaxHeight", badge)
                views.setInt(R.id.fork_widget_badge_icon, "setMaxWidth", (badge * 0.62f).roundToInt())
                views.setInt(R.id.fork_widget_badge_icon, "setMaxHeight", (badge * 0.62f).roundToInt())
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, 28f * scale)
                views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, 14f * scale)
            }
            WidgetConfigType.COMPACT -> {
                views.setTextViewText(R.id.fork_widget_steps, stepsText)
                views.setTextViewText(R.id.fork_widget_detail, content.distance)
                views.setViewVisibility(R.id.fork_widget_steps, visible(values.showSteps))
                views.setViewVisibility(R.id.fork_widget_detail, visible(values.showDistance))
                paint.color(R.id.fork_widget_steps, "setTextColor", colors.onPrimaryContainer)
                paint.color(R.id.fork_widget_detail, "setTextColor", colors.onPrimaryContainer)
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, fitSp(context, stepsText, 24f * scale, size.width - 16f, bold = true))
                views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, fitSp(context, content.distance, 13f * scale, size.width - 16f, bold = false))
            }
            WidgetConfigType.PLAIN -> {
                // Upstream's plural, with the number set large and bold.
                val quantity = if (values.stepCountFormat == WidgetStepCountFormat.SHORT && content.steps >= 1_000) 1_000_000 else content.steps
                val text = context.resources.getQuantityString(R.plurals.steps_formatted, quantity, stepsText)
                views.setTextViewText(R.id.fork_widget_steps, emphasize(text, stepsText))
                paint.color(R.id.fork_widget_steps, "setTextColor", colors.onSurface)
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, 20f * scale)
            }
            WidgetConfigType.RING -> bindRing(context, views, paint, colors, content, values, size, stepsText)
        }
        return views
    }

    private fun bindRing(
        context: Context,
        views: RemoteViews,
        paint: Painter,
        colors: ForkWidgetColors,
        content: ForkWidgetContent,
        values: WidgetConfigValues,
        size: ForkWidgetSize,
        stepsText: String,
    ) {
        val scale = values.textScale / 100f
        val density = context.resources.displayMetrics.density
        val hasGoal = content.goal > 0
        val progress = if (hasGoal) content.steps / content.goal.toFloat() else 0f

        // The ring image has 12dp padding on each side.
        val ringDp = (min(size.width, size.height) - 24f).coerceAtLeast(48f)
        val bitmapDp = (min(size.largeWidth, size.largeHeight) - 24f).coerceAtLeast(ringDp)
        val sizePx = (bitmapDp * density).roundToInt().coerceIn(48, 720)
        val strokePx = sizePx * 0.065f * scale.coerceIn(0.75f, 1.5f)
        views.setImageViewBitmap(R.id.fork_widget_ring_track, ForkRing.track(sizePx, strokePx, progress))
        views.setImageViewBitmap(R.id.fork_widget_ring_progress, ForkRing.progress(sizePx, strokePx, progress))

        val reached = if (hasGoal && progress >= 1f) values.reachedColor.colorRes?.let { colors.tone(it) } else null
        paint.color(R.id.fork_widget_ring_track, "setColorFilter", colors.track)
        paint.color(R.id.fork_widget_ring_progress, "setColorFilter", reached ?: colors.primary)
        paint.color(R.id.fork_widget_steps, "setTextColor", reached ?: colors.onSurface)
        paint.color(R.id.fork_widget_detail, "setTextColor", reached?.let { colors.onSurfaceVariant.blend(it, 0.35f) } ?: colors.onSurfaceVariant)

        views.setTextViewText(R.id.fork_widget_steps, stepsText)
        views.setViewVisibility(R.id.fork_widget_steps, visible(values.showSteps))
        views.setViewVisibility(R.id.fork_widget_detail, visible(values.showPercent))
        views.setTextViewText(
            R.id.fork_widget_detail,
            if (hasGoal) NumberFormat.getIntegerInstance().format((progress * 100f).toInt()) + "%" else content.distance,
        )
        val stepsSp = (ringDp * 0.19f).coerceIn(16f, 44f) * scale
        views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, stepsSp)
        views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, (stepsSp * 0.46f).coerceAtLeast(11f))
    }

    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE

    /** [sp], or the largest smaller size at which [text] fits [widthDp] on one line. A compact widget can be one square wide. */
    internal fun fitSp(context: Context, text: String, sp: Float, widthDp: Float, bold: Boolean): Float {
        val metrics = context.resources.displayMetrics
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        // The medium weight of the second line runs a little wider than the normal one measured here.
        val needed = paint.measureText(text) * if (bold) 1f else 1.04f
        val room = widthDp * metrics.density
        return if (needed <= room || needed <= 0f) sp else (sp * room / needed).coerceAtLeast(8f)
    }

    private fun emphasize(text: String, number: String): CharSequence {
        val start = text.indexOf(number)
        if (start < 0) return text
        return SpannableString(text).apply {
            setSpan(StyleSpan(Typeface.BOLD), start, start + number.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(1.7f), start, start + number.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Sets colors so the launcher can switch them with the system's dark mode on Android 12+. */
    private class Painter(private val views: RemoteViews, private val night: Boolean) {
        fun color(id: Int, method: String, tone: Tone) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorInt(id, method, tone.day, tone.night)
            } else {
                views.setInt(id, method, if (night) tone.night else tone.day)
            }
        }
    }

    /** The default reached color shown in the config screen's swatch row. */
    internal fun defaultReachedTone(context: Context, values: WidgetConfigValues): Tone = ForkWidgetColors(context, values).primary

    internal fun reachedTone(context: Context, values: WidgetConfigValues, color: WidgetReachedColor): Tone =
        color.colorRes?.let { ForkWidgetColors(context, values).tone(it) } ?: defaultReachedTone(context, values)
}
