@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.trends

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.ListRow
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.common.StatValue
import com.nvllz.stepsy.fork.data.TrendStats
import com.nvllz.stepsy.util.DayPartStats
import com.nvllz.stepsy.util.Util
import com.nvllz.stepsy.util.Insight
import com.nvllz.stepsy.util.RecordScope
import com.nvllz.stepsy.util.ReportBucket
import com.nvllz.stepsy.util.ReportKind
import com.nvllz.stepsy.util.ReportPeriod
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlin.math.roundToInt

private const val MAX_CUSTOM_DAYS = 366

/** The Trends screen without its data source: [state] null shows the loading indicator. */
@Composable
fun TrendsScreen(
    state: TrendsState?,
    actions: TrendsActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    if (state == null) {
        CenteredBox(modifier, contentPadding) { LoadingIndicator(Modifier.size(64.dp)) }
        return
    }
    val firstDate = state.firstDate
    if (firstDate == null) {
        CenteredBox(modifier, contentPadding) {
            EmptyCard(stringResource(R.string.reports_empty_all), R.drawable.ic_chart_bar)
        }
        return
    }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val period = state.period
    val canPrev = period.start > firstDate
    val canNext = period.end < state.today
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Column(
        modifier.fillMaxSize()
            .pointerInput(canPrev, canNext, rtl) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onHorizontalDrag = { _, amount -> total += amount },
                    onDragEnd = {
                        val t = if (rtl) -total else total
                        val threshold = 64.dp.toPx()
                        if (t <= -threshold && canNext) actions.onShift(1)
                        else if (t >= threshold && canPrev) actions.onShift(-1)
                    },
                )
            }
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(bottom = 24.dp),
    ) {
        PeriodBar(
            state, canPrev, canNext,
            onKind = { if (it == ReportKind.CUSTOM) pickerOpen = true else actions.onKind(it) },
            onShift = actions.onShift,
            onPick = { pickerOpen = true },
        )
        val data = state.data
        if (data == null) {
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        } else {
            val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            AnimatedContent(
                targetState = data,
                contentKey = { it.period },
                transitionSpec = {
                    val from = initialState.period
                    val to = targetState.period
                    if (from.kind != to.kind) {
                        fadeIn(fade) togetherWith fadeOut(fade)
                    } else {
                        val dir = if (to.start > from.start) 1 else -1
                        (slideInHorizontally(slide) { dir * it / 3 } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(slide) { -dir * it / 3 } + fadeOut(fade))
                    }.using(SizeTransform(clip = false))
                },
                label = "trendsPeriod",
            ) { d -> PeriodContent(d, state) }
        }
    }

    if (pickerOpen) {
        RangePickerDialog(
            firstDate = firstDate,
            today = state.today,
            initial = period.takeIf { it.kind == ReportKind.CUSTOM },
            onDismiss = { pickerOpen = false },
            onConfirm = { s, e ->
                pickerOpen = false
                actions.onCustomRange(s, e)
            },
        )
    }
}

@Composable
private fun CenteredBox(modifier: Modifier, contentPadding: PaddingValues, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().padding(contentPadding).padding(16.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun EmptyCard(text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ShapeBadge(icon, polygon = MaterialShapes.Cookie9Sided, size = 72.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodBar(
    state: TrendsState,
    canPrev: Boolean,
    canNext: Boolean,
    onKind: (ReportKind) -> Unit,
    onShift: (Int) -> Unit,
    onPick: () -> Unit,
) {
    val period = state.period
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val kinds = listOf(
        ReportKind.WEEK to stringResource(R.string.label_week),
        ReportKind.MONTH to stringResource(R.string.label_month),
        ReportKind.YEAR to stringResource(R.string.reports_year),
        ReportKind.CUSTOM to stringResource(R.string.goal_preset_custom),
    )
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            kinds.forEachIndexed { i, (kind, label) ->
                val checked = period.kind == kind
                ToggleButton(
                    checked = checked,
                    onCheckedChange = { onKind(kind) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) {
                    Text(label, maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { onShift(-1) }, enabled = canPrev, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_fork_stats_chevron_left), stringResource(R.string.reports_previous))
            }
            val custom = period.kind == ReportKind.CUSTOM
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                    .then(if (custom) Modifier.clickable(onClickLabel = stringResource(R.string.fork_trends_pick_range), onClick = onPick) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (custom) {
                        Icon(painterResource(R.drawable.ic_fork_stats_calendar_range), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(periodTitle(period, dates), style = MaterialTheme.typography.titleLarge, maxLines = 1, textAlign = TextAlign.Center)
                }
                periodSubtitle(period)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FilledTonalIconButton(onClick = { onShift(1) }, enabled = canNext, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_fork_stats_chevron_right), stringResource(R.string.reports_next))
            }
        }
    }
}

private fun periodTitle(p: ReportPeriod, dates: StatsDates): String = when (p.kind) {
    ReportKind.MONTH -> dates.monthYear(p.start)
    ReportKind.YEAR -> p.start.year.toString()
    else -> dates.range(p.start, p.end)
}

@Composable
private fun periodSubtitle(p: ReportPeriod): String? =
    if (p.kind == ReportKind.CUSTOM) pluralStringResource(R.plurals.days_with_count, p.days, p.days) else null

@Composable
private fun PeriodContent(d: TrendsData, state: TrendsState) {
    val prefs = state.prefs
    val report = d.report
    Column(Modifier.fillMaxWidth()) {
        if (report.isEmpty) {
            EmptyCard(stringResource(R.string.reports_empty_period), R.drawable.ic_steps, Modifier.padding(16.dp))
            return@Column
        }
        HeroCard(d, prefs)
        val insights = if (d.singleDay) d.split.rest.filterNot { it is Insight.GoalDays } else d.split.rest
        if (insights.isNotEmpty()) {
            SectionTitle(stringResource(R.string.fork_trends_insights))
            InsightGroup(insights, d, state)
        }
        if (!d.singleDay) {
            Spacer(Modifier.height(16.dp))
            ChartCard(d, state)
        }
        if (d.period.kind == ReportKind.MONTH) {
            Spacer(Modifier.height(16.dp))
            StatsCard(title = stringResource(R.string.fork_trends_calendar)) {
                HeatCalendar(
                    start = d.period.start, end = d.period.end, days = d.days, goals = prefs.goals,
                    today = state.today, firstDow = prefs.firstDow, weekdayLetters = weekdayNames(TextStyle.NARROW),
                )
            }
        }
        SectionTitle(stringResource(R.string.fork_trends_stats))
        StatsGroup(d, state)
        val weekdaysWithData = d.weekdays.count { it >= 0 }
        if (d.period.kind != ReportKind.WEEK && !d.singleDay && weekdaysWithData >= 3) {
            Spacer(Modifier.height(16.dp))
            WeekdayCard(d, prefs.firstDow)
        }
        val parts = d.parts
        if (parts != null && !d.singleDay && (prefs.hourlyOn || parts.included > 0)) {
            Spacer(Modifier.height(16.dp))
            TimeOfDayCard(parts)
        }
        if (!d.hours.isEmpty) {
            Spacer(Modifier.height(16.dp))
            HoursCard(d)
        }
    }
}

@Composable
internal fun StatsCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(20.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (title != null || subtitle != null) Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun HeroCard(d: TrendsData, prefs: StatsPrefs) {
    val cs = MaterialTheme.colorScheme
    val report = d.report
    val total = report.totalSteps
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.primaryContainer,
        contentColor = cs.onPrimaryContainer,
    ) {
        Box {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 56.dp, y = (-48).dp).size(200.dp).rotate(18f)
                    .clip(MaterialShapes.Cookie12Sided.toShape()).background(cs.primary.copy(alpha = 0.10f)),
            )
            Column(Modifier.padding(24.dp)) {
                Text(
                    stringResource(if (report.inProgress) R.string.reports_so_far else R.string.fork_trends_total),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    StatsFormat.int(total),
                    style = MaterialTheme.typography.displayLarge,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
                )
                Text(
                    pluralStringResource(R.plurals.steps_word, total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
                DeltaChip(d, Modifier.padding(top = 12.dp))
                if (!d.singleDay && report.loggedDays < report.expectedDays) {
                    Text(
                        stringResource(R.string.reports_days_logged, report.loggedDays, report.expectedDays),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroStat(StatsFormat.int(report.avgPerDay), stringResource(R.string.fork_trends_per_day), Modifier.weight(1f))
                    HeroStat(
                        StatsFormat.decimal(d.distance) + " " + stringResource(if (prefs.imperial) R.string.unit_mi else R.string.unit_km),
                        stringResource(R.string.fork_trends_distance), Modifier.weight(1f),
                    )
                    HeroStat(stringResource(R.string.fork_trends_kcal, StatsFormat.compact(d.kcal)), stringResource(R.string.fork_trends_energy), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                value, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp),
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun DeltaChip(d: TrendsData, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val delta = d.split.delta
    val same = d.split.same
    val (text, icon, colors) = when {
        delta != null -> Triple(
            stringResource(
                if (delta.paceBased) R.string.reports_vs_diff_pace else R.string.reports_vs_diff,
                StatsFormat.signedPercent(delta.percent), previousName(delta.previous),
            ),
            if (delta.percent >= 0) R.drawable.ic_fork_stats_trend_up else R.drawable.ic_fork_stats_trend_down,
            if (delta.percent >= 0) cs.primary to cs.onPrimary else cs.errorContainer to cs.onErrorContainer,
        )
        same != null -> Triple(
            stringResource(if (same.paceBased) R.string.reports_vs_same_pace else R.string.reports_vs_same, previousName(same.previous)),
            R.drawable.ic_fork_stats_trend_flat,
            cs.surfaceContainerLowest to cs.onSurface,
        )
        else -> return
    }
    Surface(modifier, shape = CircleShape, color = colors.first, contentColor = colors.second) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun previousName(p: ReportPeriod): String = when (p.kind) {
    ReportKind.WEEK -> stringResource(R.string.reports_prev_week)
    ReportKind.MONTH -> stringResource(R.string.reports_prev_month)
    ReportKind.YEAR -> stringResource(R.string.reports_prev_year)
    ReportKind.CUSTOM -> pluralStringResource(R.plurals.reports_prev_custom, p.days, p.days)
}

private class InsightLook(@DrawableRes val icon: Int, val polygon: RoundedPolygon, val tone: Int)

private fun lookOf(i: Insight): InsightLook = when (i) {
    is Insight.BestYear -> InsightLook(R.drawable.ic_trophy, MaterialShapes.Sunny, 0)
    is Insight.BestMonth -> InsightLook(R.drawable.ic_trophy, MaterialShapes.Cookie9Sided, 0)
    is Insight.BestWeek -> InsightLook(R.drawable.ic_trophy, MaterialShapes.Cookie7Sided, 0)
    is Insight.NewLongestStreak -> InsightLook(R.drawable.ic_fork_stats_bolt, MaterialShapes.SoftBurst, 1)
    is Insight.TopDay -> InsightLook(R.drawable.ic_star, MaterialShapes.Clover4Leaf, 1)
    is Insight.ActiveWeekday -> InsightLook(R.drawable.ic_firstday, MaterialShapes.Pentagon, 2)
    is Insight.GoalAfterGap -> InsightLook(R.drawable.ic_target, MaterialShapes.Flower, 2)
    else -> InsightLook(R.drawable.ic_target, MaterialShapes.Circle, 2)
}

@Composable
private fun InsightGroup(insights: List<Insight>, d: TrendsData, state: TrendsState) {
    val cs = MaterialTheme.colorScheme
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val texts = insights.map { insightText(it, dates) }
    Group {
        insights.forEachIndexed { idx, ins ->
            val look = lookOf(ins)
            val (bg, fg) = when (look.tone) {
                0 -> cs.primaryContainer to cs.onPrimaryContainer
                1 -> cs.tertiaryContainer to cs.onTertiaryContainer
                else -> cs.secondaryContainer to cs.onSecondaryContainer
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShapeBadge(look.icon, polygon = look.polygon, container = bg, content = fg, size = 44.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(texts[idx], style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun insightText(insight: Insight, dates: StatsDates): String {
    @Composable
    fun gap(days: Int): String = if (days >= 14) {
        val weeks = (days / 7.0).roundToInt()
        pluralStringResource(R.plurals.reports_weeks_count, weeks, weeks)
    } else pluralStringResource(R.plurals.days_with_count, days, days)
    return when (insight) {
        is Insight.VsPrevious -> stringResource(R.string.reports_vs_diff, StatsFormat.signedPercent(insight.delta.percent), previousName(insight.delta.previous))
        is Insight.SameAsPrevious -> stringResource(R.string.reports_vs_same, previousName(insight.previous))
        is Insight.BestYear -> stringResource(R.string.reports_best_year)
        is Insight.BestMonth -> stringResource(
            if (insight.scope == RecordScope.EVER) R.string.reports_best_month_ever else R.string.reports_best_month_year,
        )
        is Insight.BestWeek -> stringResource(
            if (insight.scope == RecordScope.EVER) R.string.reports_best_week_ever else R.string.reports_best_week_year,
        )
        is Insight.NewLongestStreak -> {
            val streak = pluralStringResource(R.plurals.days_with_count, insight.days, insight.days)
            stringResource(if (insight.ongoing) R.string.reports_streak_record_ongoing else R.string.reports_streak_record, streak)
        }
        is Insight.TopDay -> stringResource(R.string.reports_top_day, dates.withWeekday(insight.date), insight.rank)
        is Insight.ActiveWeekday -> stringResource(
            R.string.reports_active_weekday,
            insight.day.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]),
        )
        is Insight.GoalAfterGap -> if (insight.gapDays == null) stringResource(R.string.reports_goal_first_ever)
        else stringResource(R.string.reports_goal_after_gap, gap(insight.gapDays))
        is Insight.GoalDays -> stringResource(R.string.reports_goal_days_line, insight.met, insight.logged)
    }
}

@Composable
private fun weekdayNames(style: TextStyle): List<String> {
    val locale = LocalConfiguration.current.locales[0]
    return remember(style, locale) { DayOfWeek.entries.map { it.getDisplayName(style, locale) } }
}

@Composable
private fun ChartCard(d: TrendsData, state: TrendsState) {
    val report = d.report
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val shortDays = weekdayNames(TextStyle.SHORT)
    val narrowMonths = remember(LocalConfiguration.current.locales[0]) {
        java.time.Month.entries.map { it.getDisplayName(TextStyle.NARROW, java.util.Locale.getDefault()) }
    }
    var selected by remember(d.period) { mutableIntStateOf(-1) }
    val labels = report.bars.map { bar ->
        when (report.bucket) {
            ReportBucket.DAY -> if (d.period.kind == ReportKind.WEEK) shortDays[bar.start.dayOfWeek.value - 1] else bar.start.dayOfMonth.toString()
            ReportBucket.WEEK -> if (bar.start == bar.end) bar.start.dayOfMonth.toString() else "${bar.start.dayOfMonth}–${bar.end.dayOfMonth}"
            ReportBucket.MONTH -> narrowMonths[bar.start.monthValue - 1]
        }
    }
    val title = stringResource(
        when (report.bucket) {
            ReportBucket.DAY -> R.string.reports_daily_steps
            ReportBucket.WEEK -> R.string.reports_by_week
            ReportBucket.MONTH -> R.string.reports_by_month
        },
    )
    val bar = report.bars.getOrNull(selected)
    val caption = when {
        bar == null -> stringResource(R.string.fork_trends_tap_bar)
        report.bucket == ReportBucket.DAY -> stringResource(
            R.string.fork_trends_bar_day, dates.withWeekday(bar.start),
            pluralStringResource(R.plurals.steps_formatted, bar.steps.toInt(), StatsFormat.int(bar.steps)),
        )
        else -> stringResource(R.string.fork_trends_bar_range, dates.range(bar.start, bar.end), StatsFormat.int(bar.avgPerDay))
    }
    StatsCard(title = title, subtitle = caption) {
        BarChart(
            values = report.bars.map { if (it.loggedDays == 0) -1L else it.avgPerDay.toLong() },
            labels = labels,
            goal = report.goal,
            selected = selected.takeIf { it >= 0 },
            emphasized = report.barIndexOfToday,
            showValues = report.bars.size <= 7,
            description = title,
            onSelect = { i -> selected = if (selected == i) -1 else i },
        )
    }
}

@Composable
private fun StatsGroup(d: TrendsData, state: TrendsState) {
    val report = d.report
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val ctx = LocalContext.current
    Group {
        report.bestDay?.let { (date, steps) ->
            item {
                ListRow(
                    stringResource(R.string.reports_stat_best_day),
                    summary = dates.withWeekday(date),
                    icon = R.drawable.ic_star,
                ) { Text(StatsFormat.int(steps), style = MaterialTheme.typography.titleLarge) }
            }
        }
        if (report.goal > 0) {
            val rate = TrendStats.goalHitRate(report.goalDays, report.loggedDays)
            item {
                ListRow(
                    stringResource(R.string.records_goal_reached),
                    summary = stringResource(R.string.fork_trends_goal_days_summary, report.goalDays, report.loggedDays),
                    icon = R.drawable.ic_target,
                ) { PercentRing(rate) }
            }
            if (report.longestGoalRun >= 2) {
                item {
                    ListRow(stringResource(R.string.reports_stat_goal_run), icon = R.drawable.ic_fork_stats_bolt) {
                        Text(
                            pluralStringResource(R.plurals.days_with_count, report.longestGoalRun, report.longestGoalRun),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }
        }
        if (!d.singleDay) {
            d.median?.let { m ->
                item {
                    ListRow(
                        stringResource(R.string.fork_trends_median),
                        summary = stringResource(R.string.fork_trends_median_summary),
                        icon = R.drawable.ic_chart_bar,
                    ) { Text(StatsFormat.int(m), style = MaterialTheme.typography.titleLarge) }
                }
            }
            d.weekSplit?.let { w ->
                item {
                    ListRow(
                        stringResource(R.string.fork_trends_week_split),
                        summary = stringResource(R.string.fork_trends_week_split_summary, StatsFormat.int(w.weekday), StatsFormat.int(w.weekend)),
                        icon = R.drawable.ic_firstday,
                    )
                }
            }
        }
        d.projection?.let { p ->
            item {
                ListRow(
                    stringResource(R.string.fork_trends_projection),
                    summary = stringResource(R.string.fork_trends_projection_summary),
                    icon = R.drawable.ic_progress,
                ) { Text(StatsFormat.int(p), style = MaterialTheme.typography.titleLarge) }
            }
        }
        d.dayStarts?.let { ds ->
            item {
                ListRow(
                    stringResource(R.string.fork_trends_day_starts),
                    summary = if (ds.days >= 2) stringResource(
                        R.string.fork_trends_day_starts_summary,
                        Util.timeLabel(ctx, ds.earliest), Util.timeLabel(ctx, ds.latest), ds.days,
                    ) else null,
                    icon = R.drawable.ic_clock,
                ) { Text(Util.timeLabel(ctx, ds.average), style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

/** A wavy progress ring with the percentage in the middle. */
@Composable
internal fun PercentRing(percent: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(56.dp), contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(progress = { percent / 100f }, modifier = Modifier.size(56.dp))
        Text(StatsFormat.percent(percent / 100.0), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun WeekdayCard(d: TrendsData, firstDow: DayOfWeek) {
    val locale = LocalConfiguration.current.locales[0]
    val best = TrendStats.bestWeekday(d.weekdays)
    val values = TrendStats.fromFirstDay(d.weekdays.map { it.toLong() }, firstDow)
    val labels = TrendStats.fromFirstDay(weekdayNames(TextStyle.SHORT), firstDow)
    val highlight = best?.let { (it - (firstDow.value - 1) + 7) % 7 }
    StatsCard(
        title = stringResource(R.string.fork_trends_best_weekday),
        subtitle = best?.let { stringResource(R.string.fork_trends_best_weekday_summary, DayOfWeek.of(it + 1).getDisplayName(TextStyle.FULL, locale)) },
    ) {
        BarChart(values, labels, goal = d.report.goal, highlight = highlight, showValues = true, chartHeight = 128.dp)
    }
}

@Composable
private fun TimeOfDayCard(parts: DayPartStats) {
    val cs = MaterialTheme.colorScheme
    var help by remember { mutableStateOf(false) }
    val enough = parts.included >= 3 && parts.included * 2 >= parts.rowsInRange
    val shares = TrendStats.shares(parts.steps)
    // Upstream stores night, morning, afternoon, evening; show the day in walking order.
    val list = listOf(
        DayPart(shares[1], stringResource(R.string.reports_part_morning), R.drawable.ic_morning, cs.primary, cs.onPrimary),
        DayPart(shares[2], stringResource(R.string.reports_part_afternoon), R.drawable.ic_afternoon, cs.tertiary, cs.onTertiary),
        DayPart(shares[3], stringResource(R.string.reports_part_evening), R.drawable.ic_evening, cs.secondary, cs.onSecondary),
        DayPart(shares[0], stringResource(R.string.reports_part_night), R.drawable.ic_night, cs.tertiaryContainer, cs.onTertiaryContainer),
    )
    val headline = if (enough) rhythmHeadline(parts) else null
    val coverage = if (parts.included < parts.rowsInRange) stringResource(R.string.reports_hourly_coverage, parts.included, parts.rowsInRange) else null
    StatsCard(
        title = stringResource(R.string.reports_time_of_day),
        subtitle = headline,
        onClick = if (parts.included < parts.rowsInRange) ({ help = true }) else null,
    ) {
        if (enough) {
            SegmentedBar(list)
            Spacer(Modifier.height(20.dp))
            DayPartLegend(list, percent = { StatsFormat.percent(it.toDouble()) })
        } else {
            Text(stringResource(R.string.reports_rhythm_not_enough), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        if (coverage != null) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_info), null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(coverage, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            confirmButton = { TextButton(onClick = { help = false }) { Text(stringResource(android.R.string.ok)) } },
            title = { Text(stringResource(R.string.reports_time_of_day)) },
            text = {
                Text(
                    if (parts.included == 0) stringResource(
                        R.string.hourly_average_empty_message,
                        pluralStringResource(R.plurals.days_with_count, parts.rowsInRange, parts.rowsInRange),
                    ) else stringResource(R.string.hourly_average_message, parts.included, parts.rowsInRange),
                )
            },
        )
    }
}

@Composable
private fun rhythmHeadline(stats: DayPartStats): String {
    val leader = stats.leader
    if (leader == null || stats.share(leader) < 0.35f) return stringResource(R.string.reports_rhythm_balanced)
    return stringResource(
        when (leader) {
            0 -> R.string.reports_rhythm_night
            1 -> R.string.reports_rhythm_morning
            2 -> R.string.reports_rhythm_afternoon
            else -> R.string.reports_rhythm_evening
        },
    )
}

@Composable
private fun HoursCard(d: TrendsData) {
    val is24 = rememberIs24Hour()
    val hours = d.hours
    StatsCard(title = stringResource(R.string.fork_trends_hours)) {
        HourStrip(hours.totals, hours.peakHour, is24)
        Spacer(Modifier.height(16.dp))
        Row {
            val peak = hours.peakHour
            StatValue(
                if (peak == null) "–" else "${StatsFormat.hour(peak, is24)}–${StatsFormat.hour(peak + 1, is24)}",
                stringResource(R.string.fork_trends_peak_hour),
                Modifier.weight(1f),
                emphasis = true,
            )
            StatValue(
                StatsFormat.decimal(hours.activeHoursPerDay.toDouble()),
                stringResource(R.string.fork_trends_active_hours),
                Modifier.weight(1f),
                emphasis = true,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.fork_trends_active_hours_summary, StatsFormat.int(TrendStats.ACTIVE_HOUR_STEPS)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
