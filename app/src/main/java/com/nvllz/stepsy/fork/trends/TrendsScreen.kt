@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.trends

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import com.nvllz.stepsy.fork.common.HeroStats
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
import java.time.LocalDate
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
            ) { d -> PeriodContent(d, state, actions.onOpenDay) }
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
        Choices(kinds.map { it.second }, selected = kinds.indexOfFirst { it.first == period.kind }, onSelect = { onKind(kinds[it].first) })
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
                    Text(periodTitle(period, dates), style = MaterialTheme.typography.titleLarge, maxLines = 2, textAlign = TextAlign.Center)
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

/** Connected buttons to pick one of [labels]. */
@Composable
private fun Choices(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    unchecked: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { i, label ->
            ToggleButton(
                checked = i == selected,
                onCheckedChange = { onSelect(i) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ToggleButtonDefaults.colors(containerColor = unchecked),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                Text(label, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp))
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

/** The period in three blocks: the total, one chart, and the rhythm behind it, with what stood out in between. */
@Composable
private fun PeriodContent(d: TrendsData, state: TrendsState, onOpenDay: ((LocalDate) -> Unit)?) {
    Column(Modifier.fillMaxWidth()) {
        if (d.report.isEmpty) {
            EmptyCard(stringResource(R.string.reports_empty_period), R.drawable.ic_steps, Modifier.padding(16.dp))
            return@Column
        }
        HeroCard(d, state.prefs)
        if (!d.singleDay) {
            Spacer(Modifier.height(16.dp))
            if (d.period.kind == ReportKind.MONTH) MonthCard(d, state, onOpenDay) else ChartCard(d, state, onOpenDay)
        }
        Highlights(d, state, onOpenDay)
        RhythmCard(d, state.prefs)
    }
}

@Composable
internal fun StatsCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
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
                    style = MaterialTheme.typography.displayLargeEmphasized,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
                )
                Text(
                    pluralStringResource(R.plurals.steps_word, total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeltaChip(d)
                    d.projection?.let {
                        TrendChip(stringResource(R.string.fork_trends_projection, StatsFormat.int(it)), R.drawable.ic_progress, cs.surfaceContainerLowest, cs.onSurface)
                    }
                }
                if (!d.singleDay && report.loggedDays < report.expectedDays) {
                    Text(
                        stringResource(R.string.reports_days_logged, report.loggedDays, report.expectedDays),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                HeroStats(
                    listOf(
                        StatsFormat.int(report.avgPerDay) to stringResource(R.string.fork_trends_per_day),
                        StatsFormat.decimal(d.distance) + " " + stringResource(if (prefs.imperial) R.string.unit_mi else R.string.unit_km) to
                            stringResource(R.string.fork_trends_distance),
                        stringResource(R.string.fork_trends_kcal, StatsFormat.compact(d.kcal)) to stringResource(R.string.fork_trends_energy),
                    ),
                )
            }
        }
    }
}

@Composable
private fun DeltaChip(d: TrendsData) {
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
    TrendChip(text, icon, colors.first, colors.second)
}

@Composable
private fun TrendChip(text: String, @DrawableRes icon: Int, container: Color, content: Color) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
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

/** What stood out, then the best day and the goal. How often the goal was reached has its own row, so upstream's line about it stays out. */
@Composable
private fun Highlights(d: TrendsData, state: TrendsState, onOpenDay: ((LocalDate) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val report = d.report
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val best = report.bestDay.takeUnless { d.singleDay }
    val insights = d.split.rest.filterNot { it is Insight.GoalDays }
    // The best day's own row says it ranks among the best ever, instead of a second row about the same day.
    val bestRank = insights.filterIsInstance<Insight.TopDay>().firstOrNull { it.date == best?.first }
    val rows = (insights - setOfNotNull(bestRank)).map { it to insightText(it, dates) }
    val bestSummary = bestRank?.let { insightText(it, dates) } ?: best?.let { dates.withWeekday(it.first) }
    val open = stringResource(R.string.fork_trends_open_day)
    if (rows.isEmpty() && best == null && report.goal <= 0) return

    SectionTitle(stringResource(R.string.fork_trends_insights))
    Group {
        rows.forEach { (insight, text) ->
            val look = lookOf(insight)
            val (bg, fg) = when (look.tone) {
                0 -> cs.primaryContainer to cs.onPrimaryContainer
                1 -> cs.tertiaryContainer to cs.onTertiaryContainer
                else -> cs.secondaryContainer to cs.onSecondaryContainer
            }
            val day = (insight as? Insight.TopDay)?.date
            item(onClick = if (day != null && onOpenDay != null) ({ onOpenDay(day) }) else null, onClickLabel = open) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShapeBadge(look.icon, polygon = look.polygon, container = bg, content = fg, size = 44.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
        best?.let { (date, steps) ->
            item(onClick = onOpenDay?.let { { it(date) } }, onClickLabel = open) {
                ListRow(stringResource(R.string.reports_stat_best_day), summary = bestSummary, icon = R.drawable.ic_star) {
                    Spacer(Modifier.width(12.dp))
                    Text(StatsFormat.int(steps), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (report.goal > 0) item {
            val days = stringResource(R.string.fork_trends_goal_days_summary, report.goalDays, report.loggedDays)
            val run = report.longestGoalRun
            ListRow(
                stringResource(R.string.records_goal_reached),
                summary = if (run < 2) days
                else stringResource(R.string.fork_trends_goal_run, days, pluralStringResource(R.plurals.days_with_count, run, run)),
                icon = R.drawable.ic_target,
            ) { PercentRing(TrendStats.goalHitRate(report.goalDays, report.loggedDays)) }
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

/** The month's chart is its calendar. */
@Composable
private fun MonthCard(d: TrendsData, state: TrendsState, onOpenDay: ((LocalDate) -> Unit)?) {
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    StatsCard(
        title = stringResource(R.string.reports_daily_steps),
        subtitle = if (onOpenDay != null) stringResource(R.string.fork_trends_tap_day) else null,
    ) {
        HeatCalendar(
            start = d.period.start, end = d.period.end, days = d.days, goals = state.prefs.goals,
            today = state.today, firstDow = state.prefs.firstDow, weekdayLetters = weekdayNames(TextStyle.NARROW),
            dayName = dates::withWeekday, onDay = onOpenDay,
        )
    }
}

@Composable
private fun ChartCard(d: TrendsData, state: TrendsState, onOpenDay: ((LocalDate) -> Unit)?) {
    val report = d.report
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    val shortDays = weekdayNames(TextStyle.SHORT)
    val narrowMonths = remember(LocalConfiguration.current.locales[0]) {
        java.time.Month.entries.map { it.getDisplayName(TextStyle.NARROW, java.util.Locale.getDefault()) }
    }
    var selected by rememberSaveable(d.period.start.toString(), d.period.end.toString()) { mutableIntStateOf(-1) }
    val labels = report.bars.map { bar ->
        when (report.bucket) {
            ReportBucket.DAY -> if (d.period.kind == ReportKind.WEEK) shortDays[bar.start.dayOfWeek.value - 1] else bar.start.dayOfMonth.toString()
            ReportBucket.WEEK -> if (bar.start == bar.end) bar.start.dayOfMonth.toString() else "${bar.start.dayOfMonth}–${bar.end.dayOfMonth}"
            ReportBucket.MONTH -> narrowMonths[bar.start.monthValue - 1]
        }
    }
    val texts = report.bars.map { bar ->
        if (report.bucket == ReportBucket.DAY) stringResource(
            R.string.fork_trends_bar_day, dates.withWeekday(bar.start),
            pluralStringResource(R.plurals.steps_formatted, bar.steps.toInt(), StatsFormat.int(bar.steps)),
        )
        else stringResource(R.string.fork_trends_bar_range, dates.range(bar.start, bar.end), StatsFormat.int(bar.avgPerDay))
    }
    StatsCard(
        title = stringResource(
            when (report.bucket) {
                ReportBucket.DAY -> R.string.reports_daily_steps
                ReportBucket.WEEK -> R.string.reports_by_week
                ReportBucket.MONTH -> R.string.reports_by_month
            },
        ),
        subtitle = texts.getOrNull(selected) ?: stringResource(R.string.fork_trends_tap_bar),
    ) {
        BarChart(
            values = report.bars.map { if (it.loggedDays == 0) -1L else it.avgPerDay.toLong() },
            labels = labels,
            goal = report.goal,
            selected = selected.takeIf { it >= 0 },
            emphasized = report.barIndexOfToday,
            showValues = report.bars.size <= 7,
            chartHeight = 200.dp,
            descriptions = texts,
            onSelect = { i -> selected = if (selected == i) -1 else i },
        )
        val day = report.bars.getOrNull(selected)?.takeIf { report.bucket == ReportBucket.DAY && it.loggedDays > 0 }?.start
        if (onOpenDay != null) AnimatedVisibility(day != null, Modifier.align(Alignment.End)) {
            TextButton(onClick = { day?.let(onOpenDay) }) { Text(stringResource(R.string.fork_trends_open_day)) }
        }
    }
}

/** A wavy progress ring with the percentage in the middle. */
@Composable
internal fun PercentRing(percent: Int, modifier: Modifier = Modifier) {
    val size = 56.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(progress = { percent / 100f }, modifier = Modifier.size(size))
        Text(StatsFormat.percent(percent / 100.0), style = MaterialTheme.typography.labelMedium)
    }
}

/** When you walk: by weekday or by hour, one at a time. A week has no weekday averages, so only its hours. */
@Composable
private fun RhythmCard(d: TrendsData, prefs: StatsPrefs) {
    val weekdays = d.period.kind != ReportKind.WEEK && d.weekdays.count { it >= 0 } >= 3
    val hours = !d.hours.isEmpty || !d.singleDay && d.parts != null && (prefs.hourlyOn || d.parts.included > 0)
    if (!weekdays && !hours) return
    var byHour by rememberSaveable { mutableStateOf(false) }
    val showHours = hours && (byHour || !weekdays)
    val best = TrendStats.bestWeekday(d.weekdays)
    Spacer(Modifier.height(16.dp))
    StatsCard(
        title = stringResource(R.string.fork_trends_rhythm),
        subtitle = if (showHours) d.parts?.takeIf(::hasRhythm)?.let { rhythmHeadline(it) } else best?.let {
            stringResource(R.string.fork_trends_best_weekday_summary, DayOfWeek.of(it + 1).getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]))
        },
    ) {
        if (weekdays && hours) {
            Choices(
                listOf(stringResource(R.string.fork_trends_weekdays), stringResource(R.string.fork_trends_hours)),
                selected = if (showHours) 1 else 0,
                onSelect = { byHour = it == 1 },
                unchecked = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(Modifier.height(20.dp))
        }
        if (showHours) HoursOfDay(d) else Weekdays(d, prefs.firstDow, best)
    }
}

@Composable
private fun Weekdays(d: TrendsData, firstDow: DayOfWeek, best: Int?) {
    val averages = TrendStats.fromFirstDay(d.weekdays.map { it.toLong() }, firstDow)
    val names = TrendStats.fromFirstDay(weekdayNames(TextStyle.FULL), firstDow)
    BarChart(
        averages, TrendStats.fromFirstDay(weekdayNames(TextStyle.SHORT), firstDow),
        goal = d.report.goal,
        highlight = best?.let { (it - (firstDow.value - 1) + 7) % 7 },
        showValues = true,
        chartHeight = 128.dp,
        descriptions = averages.mapIndexed { i, v -> stringResource(R.string.fork_trends_bar_range, names[i], StatsFormat.int(maxOf(v, 0))) },
    )
}

@Composable
private fun HoursOfDay(d: TrendsData) {
    val cs = MaterialTheme.colorScheme
    val is24 = rememberIs24Hour()
    val ctx = LocalContext.current
    val hours = d.hours
    if (hours.isEmpty) {
        Text(stringResource(R.string.reports_rhythm_not_enough), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
    } else {
        HourStrip(hours.totals, hours.peakHour, is24)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val peak = hours.peakHour
            StatValue(
                if (peak == null) "–" else "${StatsFormat.hour(peak, is24)}–${StatsFormat.hour(peak + 1, is24)}",
                stringResource(R.string.fork_trends_peak_hour),
                Modifier.weight(1f),
            )
            StatValue(
                StatsFormat.decimal(hours.activeHoursPerDay.toDouble()),
                stringResource(R.string.fork_trends_active_hours),
                Modifier.weight(1f),
            )
            d.dayStarts?.let { StatValue(Util.timeLabel(ctx, it.average), stringResource(R.string.fork_trends_day_starts), Modifier.weight(1f)) }
        }
    }
    val notes = listOfNotNull(
        d.dayStarts?.takeIf { it.days >= 2 }?.let {
            stringResource(R.string.fork_trends_day_starts_summary, Util.timeLabel(ctx, it.earliest), Util.timeLabel(ctx, it.latest), it.days)
        },
        if (hours.isEmpty) null else stringResource(R.string.fork_trends_active_hours_summary, StatsFormat.int(TrendStats.ACTIVE_HOUR_STEPS)),
        d.parts?.takeIf { it.included < it.rowsInRange }?.let { stringResource(R.string.reports_hourly_coverage, it.included, it.rowsInRange) },
    )
    if (notes.isNotEmpty()) Spacer(Modifier.height(12.dp))
    notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
}

/** Enough days with hours to say when you walk. */
private fun hasRhythm(parts: DayPartStats) = parts.included >= 3 && parts.included * 2 >= parts.rowsInRange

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
