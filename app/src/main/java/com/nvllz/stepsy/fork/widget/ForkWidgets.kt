package com.nvllz.stepsy.fork.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.day.GoalHistory
import com.nvllz.stepsy.ui.MainActivity
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import com.nvllz.stepsy.ui.widgetconfig.WidgetPrefs
import com.nvllz.stepsy.ui.widgetconfig.WidgetReachedColor
import com.nvllz.stepsy.ui.widgetconfig.WidgetStepCountFormat
import com.nvllz.stepsy.ui.widgetconfig.WidgetThemeMode
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One day of the wide ring: its steps against the goal it had. */
data class ForkWidgetDay(val date: LocalDate, val steps: Int, val goal: Int) {
    val reached: Boolean get() = goal > 0 && steps >= goal
}

/** What a widget shows: today's steps, the distance line and the daily goal (0 = no goal). */
data class ForkWidgetContent(
    val steps: Int,
    val distance: String,
    val goal: Int,
    val paused: Boolean = false,
    /** The last seven days, today last; only the ring widget has them. */
    val week: List<ForkWidgetDay> = emptyList(),
) {
    companion object {
        /** Live values from upstream's preferences. */
        fun current(context: Context, steps: Int, type: WidgetConfigType) = ForkWidgetContent(
            steps = steps,
            distance = context.getString(R.string.distance_today, Util.stepsToDistance(steps), Util.distanceUnit()),
            goal = if (type == WidgetConfigType.RING) AppPreferences.dailyGoalTarget else 0,
            paused = AppPreferences.isPaused,
            week = if (type == WidgetConfigType.RING) week(context, steps) else emptyList(),
        )

        /** The last seven days with [today] as the running count. */
        internal fun week(context: Context, today: Int): List<ForkWidgetDay> {
            val last = LocalDate.parse(Util.todayDateString())
            val days = (6L downTo 0L).map { last.minusDays(it) }
            val steps = Database.getInstance(context).getEntries(days.first().toString(), last.toString()).associate { it.date to it.steps }
            val goals = GoalHistory.read(context)
            return days.map { ForkWidgetDay(it, if (it == last) today else steps[it.toString()] ?: 0, goals.on(it)) }
        }
    }
}

/**
 * The widget's size in dp as the launcher reports it. [width] and [height] are the smaller size of
 * the two orientations and set the text size; the large pair sets the ring bitmap's size, so the
 * launcher only ever scales it down.
 */
data class ForkWidgetSize(val width: Float, val height: Float, val largeWidth: Float = width, val largeHeight: Float = height) {
    /** Room for the last seven days beside the ring, held upright. Anything near a square stays the ring alone. */
    val wide: Boolean get() = width >= 240f && width >= largeHeight * 1.35f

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
    val dynamic = values.useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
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

    /** What the widgets last showed besides the steps and goal that upstream's WidgetManager compares. */
    private var shown: Any? = null

    /**
     * Hook in WidgetManager, which skips an update when steps and goal are the same: true when
     * counting was paused or resumed, or one of the last seven days changed.
     */
    @JvmStatic
    @Synchronized
    fun changed(context: Context, steps: Int): Boolean {
        val now = AppPreferences.isPaused to ForkWidgetContent.week(context, steps).dropLast(1)
        if (now == shown) return false
        shown = now
        return true
    }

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
        val wide = type == WidgetConfigType.RING && size.wide && content.week.isNotEmpty()
        val views = RemoteViews(
            context.packageName,
            when (type) {
                WidgetConfigType.ICON -> R.layout.fork_widget_icon
                WidgetConfigType.COMPACT -> R.layout.fork_widget_compact
                WidgetConfigType.PLAIN -> R.layout.fork_widget_plain
                WidgetConfigType.RING -> if (wide) R.layout.fork_widget_ring_week else R.layout.fork_widget_ring
            },
        )
        val paint = Painter(views, night)

        // In Stepsy green the compact widget keeps its own green tile.
        val greenTile = type == WidgetConfigType.COMPACT && !colors.dynamic
        val number = if (greenTile) colors.onPrimaryContainer else colors.onSurface
        val label = if (greenTile) colors.onPrimaryContainer else colors.onSurfaceVariant
        paint.color(R.id.fork_widget_bg, "setColorFilter", if (greenTile) colors.primaryContainer else colors.surface)
        views.setInt(R.id.fork_widget_bg, "setImageAlpha", (255 * values.opacity / 100f).roundToInt().coerceIn(0, 255))

        views.setViewVisibility(R.id.fork_widget_paused, visible(content.paused))
        paint.color(R.id.fork_widget_paused, "setColorFilter", label)

        val stepsText = values.stepCountFormat.format(context, content.steps)
        when (type) {
            WidgetConfigType.ICON -> {
                views.setTextViewText(R.id.fork_widget_steps, stepsText)
                views.setTextViewText(R.id.fork_widget_detail, content.distance)
                views.setViewVisibility(R.id.fork_widget_steps, visible(values.showSteps))
                views.setViewVisibility(R.id.fork_widget_detail, visible(values.showDistance))
                paint.color(R.id.fork_widget_steps, "setTextColor", number)
                paint.color(R.id.fork_widget_detail, "setTextColor", label)
                paint.color(R.id.fork_widget_badge_shape, "setColorFilter", colors.primaryContainer)
                paint.color(R.id.fork_widget_badge_icon, "setColorFilter", colors.onPrimaryContainer)
                val density = context.resources.displayMetrics.density
                val badge = (48f * scale * density).roundToInt()
                views.setInt(R.id.fork_widget_badge_shape, "setMaxWidth", badge)
                views.setInt(R.id.fork_widget_badge_shape, "setMaxHeight", badge)
                views.setInt(R.id.fork_widget_badge_icon, "setMaxWidth", (badge * 0.62f).roundToInt())
                views.setInt(R.id.fork_widget_badge_icon, "setMaxHeight", (badge * 0.62f).roundToInt())
                // The padding on both sides, the badge and the space after it.
                val room = size.width - 2 * PADDING - 48f * scale - 14f
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, fitSp(context, stepsText, NUMBER_SP * scale, room))
                views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, fitSp(context, content.distance, LABEL_SP * scale, room))
            }
            WidgetConfigType.COMPACT -> {
                views.setTextViewText(R.id.fork_widget_steps, stepsText)
                views.setTextViewText(R.id.fork_widget_detail, content.distance)
                views.setViewVisibility(R.id.fork_widget_steps, visible(values.showSteps))
                views.setViewVisibility(R.id.fork_widget_detail, visible(values.showDistance))
                paint.color(R.id.fork_widget_steps, "setTextColor", number)
                paint.color(R.id.fork_widget_detail, "setTextColor", label)
                // Centered on one home screen square, so the text may come closer to the edge than elsewhere.
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, fitSp(context, stepsText, NUMBER_SP * scale, size.width - PADDING))
                views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, fitSp(context, content.distance, LABEL_SP * scale, size.width - PADDING))
            }
            WidgetConfigType.PLAIN -> {
                // Upstream's plural, split into the number and the word after it.
                val quantity = if (values.stepCountFormat == WidgetStepCountFormat.SHORT && content.steps >= 1_000) 1_000_000 else content.steps
                val text = context.resources.getQuantityString(R.plurals.steps_formatted, quantity, stepsText)
                val word = if (text.startsWith(stepsText)) text.removePrefix(stepsText).trim() else ""
                val count = if (word.isEmpty()) text else stepsText
                views.setTextViewText(R.id.fork_widget_steps, count)
                views.setTextViewText(R.id.fork_widget_detail, word)
                views.setViewVisibility(R.id.fork_widget_detail, visible(word.isNotEmpty()))
                paint.color(R.id.fork_widget_steps, "setTextColor", number)
                paint.color(R.id.fork_widget_detail, "setTextColor", label)
                val room = size.width - 2 * PADDING - if (word.isEmpty()) 0f else 5f + textDp(context, word, LABEL_SP * scale)
                views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, fitSp(context, count, NUMBER_SP * scale, room))
                views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, LABEL_SP * scale)
            }
            WidgetConfigType.RING -> {
                val ring = if (!wide) size else size.copy(width = size.width * RING_SHARE, largeWidth = size.largeWidth * RING_SHARE)
                bindRing(context, views, paint, colors, content, values, ring, stepsText)
                if (wide) bindWeek(context, views, paint, colors, content.week, size)
            }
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
        // A large ring gets a larger number, a small one a number that stays inside it.
        val wantedSp = (ringDp * 0.19f).coerceIn(NUMBER_SP, 44f) * scale
        val stepsSp = fitSp(context, stepsText, wantedSp, ringDp * 0.68f)
        views.setTextViewTextSize(R.id.fork_widget_steps, TypedValue.COMPLEX_UNIT_SP, stepsSp)
        views.setTextViewTextSize(R.id.fork_widget_detail, TypedValue.COMPLEX_UNIT_SP, (stepsSp * LABEL_SP / NUMBER_SP).coerceAtLeast(11f))
    }

    /** Seven dots that fill up with the steps of their day. A day that made its goal is a cookie. */
    private fun bindWeek(context: Context, views: RemoteViews, paint: Painter, colors: ForkWidgetColors, week: List<ForkWidgetDay>, size: ForkWidgetSize) {
        val density = context.resources.displayMetrics.density
        val dot = min(26f, (size.width * (1 - RING_SHARE) - 20f) / week.size) * density
        week.forEachIndexed { i, day ->
            val (track, fill, name) = WEEK_IDS[i]
            val share = if (day.goal > 0) (day.steps / day.goal.toFloat()).coerceIn(0f, 1f) else 0f
            views.setViewVisibility(track, if (day.reached) View.INVISIBLE else View.VISIBLE)
            paint.color(track, "setColorFilter", colors.track)
            views.setViewVisibility(fill, if (share > 0f) View.VISIBLE else View.INVISIBLE)
            views.setImageViewResource(fill, if (day.reached) R.drawable.ic_fork_widget_cookie else R.drawable.fork_widget_dot)
            // The filled area, not its width, grows with the steps.
            val inset = if (day.reached) 0 else (dot * (1f - sqrt(share)) / 2f).roundToInt().coerceAtLeast((2 * density).roundToInt())
            views.setViewPadding(fill, inset, inset, inset, inset)
            paint.color(fill, "setColorFilter", if (day.reached) colors.primary else colors.primary.blend(colors.track, 0.45f))
            views.setTextViewText(name, day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()))
            paint.color(name, "setTextColor", if (i == week.lastIndex) colors.onSurface else colors.onSurfaceVariant)
        }
        val title = if (week.last().goal > 0) context.getString(R.string.fork_widget_week, week.count { it.reached }, week.size)
        else context.getString(R.string.fork_widget_week_total, Util.formatSteps(week.sumOf { it.steps }), week.size)
        views.setTextViewText(R.id.fork_widget_week_title, title)
        paint.color(R.id.fork_widget_week_title, "setTextColor", colors.onSurfaceVariant)
    }

    /** What the widgets of Stepsy, Clock and Trekk share, next to the colors in values-v31/fork_widget.xml. */
    private const val NUMBER_SP = 28f
    private const val LABEL_SP = 13f
    private const val PADDING = 16f

    /** The ring's share of a wide widget, as in fork_widget_ring_week.xml. */
    private const val RING_SHARE = 0.46f

    private val WEEK_IDS = listOf(
        Triple(R.id.fork_widget_day_track_0, R.id.fork_widget_day_fill_0, R.id.fork_widget_day_name_0),
        Triple(R.id.fork_widget_day_track_1, R.id.fork_widget_day_fill_1, R.id.fork_widget_day_name_1),
        Triple(R.id.fork_widget_day_track_2, R.id.fork_widget_day_fill_2, R.id.fork_widget_day_name_2),
        Triple(R.id.fork_widget_day_track_3, R.id.fork_widget_day_fill_3, R.id.fork_widget_day_name_3),
        Triple(R.id.fork_widget_day_track_4, R.id.fork_widget_day_fill_4, R.id.fork_widget_day_name_4),
        Triple(R.id.fork_widget_day_track_5, R.id.fork_widget_day_fill_5, R.id.fork_widget_day_name_5),
        Triple(R.id.fork_widget_day_track_6, R.id.fork_widget_day_fill_6, R.id.fork_widget_day_name_6),
    )

    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE

    /** [sp], or the largest smaller size at which [text] fits [widthDp] on one line. A compact widget can be one square wide. */
    internal fun fitSp(context: Context, text: String, sp: Float, widthDp: Float): Float {
        val needed = textDp(context, text, sp)
        return if (needed <= widthDp || needed <= 0f) sp else (sp * widthDp / needed).coerceAtLeast(8f)
    }

    /** The width of [text] in dp, in the medium weight every widget text has. */
    private fun textDp(context: Context, text: String, sp: Float): Float {
        val metrics = context.resources.displayMetrics
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        return paint.measureText(text) / metrics.density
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
