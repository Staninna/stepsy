@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.data.TodayStats
import java.text.NumberFormat
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** Within this many steps of a usual day counts as on pace. */
private const val EVEN_STEPS = 100

/**
 * The Today tab: one day's steps as a hero ring, its stats, pace and hourly chart. Stateless apart
 * from which sheet is open; [showCalendar] comes from the top bar's calendar action.
 */
@Composable
fun TodayScreen(
    state: TodayState,
    actions: TodayActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    showCalendar: Boolean = false,
    onCalendarDismiss: () -> Unit = {},
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val lower = minOf(state.minDate, state.today)

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        AnimatedVisibility(
            visible = state.stepsBlocked,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            BlockedCard(actions.onFixSteps, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
        WeekStrip(state, actions.onSelectDay)
        Spacer(Modifier.height(12.dp))
        StepsHero(
            steps = state.steps,
            goal = state.goal,
            paused = state.paused && state.isToday,
            onEdit = { editing = true },
            onSwipe = { dir ->
                val next = state.day.plusDays(dir.toLong())
                if (next <= state.today && next >= lower) actions.onSelectDay(next)
            },
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 32.dp),
        )
        Spacer(Modifier.height(16.dp))
        HeroActions(state, actions, onEdit = { editing = true }, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (state.goal <= 0) {
            TextButton(onClick = actions.onOpenGoals, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) {
                Icon(painterResource(R.drawable.ic_target), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.fork_home_set_goal))
            }
        }
        Spacer(Modifier.height(24.dp))

        Column(
            Modifier.padding(horizontal = 16.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.usual?.let { UsualCard(it, state.day, state.usualTime) }
            StatGrid(state)
            if (state.isToday) AimRow(state)
            state.trend?.let { TrendTile(it) }
            if (state.hourlyEnabled) {
                // Keyed by day, so a new day starts without a selected hour and replays the reveal.
                key(state.day) {
                    HourlyCard(
                        hourly = state.hourly,
                        loading = state.loading,
                        line = state.chartLine,
                        goal = state.goal,
                        onLine = actions.onChartLine,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (editing) {
        EditStepsSheet(
            current = state.steps,
            dateLabel = if (state.isToday) stringResource(R.string.label_today) else state.dateLabel,
            onSave = actions.onSaveSteps,
            onDismiss = { editing = false },
        )
    }
    if (showCalendar) {
        CalendarSheet(state, onSelect = { actions.onSelectDay(it); onCalendarDismiss() }, onDismiss = onCalendarDismiss)
    }
}

/** Pause or resume as a split button (the side part opens the pause options) next to edit. */
@Composable
private fun HeroActions(state: TodayState, actions: TodayActions, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.isToday) {
            val label = stringResource(if (state.paused) R.string.action_resume else R.string.action_pause)
            val options = stringResource(R.string.fork_home_pause_options)
            SplitButtonLayout(
                leadingButton = {
                    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                        Icon(
                            painterResource(if (state.paused) R.drawable.ic_play else R.drawable.ic_pause),
                            contentDescription = null,
                            modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                        )
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(label)
                    }
                    if (state.paused) SplitButtonDefaults.LeadingButton(onClick = actions.onTogglePause, content = content)
                    else SplitButtonDefaults.TonalLeadingButton(onClick = actions.onTogglePause, content = content)
                },
                trailingButton = {
                    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                        Icon(
                            painterResource(R.drawable.ic_fork_home_expand),
                            contentDescription = null,
                            modifier = Modifier.size(SplitButtonDefaults.TrailingIconSize),
                        )
                    }
                    val described = Modifier.semantics { contentDescription = options }
                    if (state.paused) {
                        SplitButtonDefaults.TrailingButton(
                            checked = false, onCheckedChange = { actions.onPauseOptions() }, modifier = described,
                            enabled = false, content = content,
                        )
                    } else {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = false, onCheckedChange = { actions.onPauseOptions() }, modifier = described, content = content,
                        )
                    }
                },
            )
        }
        OutlinedButton(onClick = onEdit, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_fork_home_edit), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.fork_home_edit_steps))
        }
    }
}

@Composable
private fun BlockedCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(R.drawable.ic_activity, polygon = MaterialShapes.Burst, container = colors.error, content = colors.onError)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.onboarding_strip_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.onboarding_strip_summary), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(painterResource(R.drawable.ic_fork_home_chevron_right), contentDescription = null)
        }
    }
}

@Composable
private fun UsualCard(usual: TodayStats.Usual, day: java.time.LocalDate, time: String) {
    val colors = MaterialTheme.colorScheme
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val weekday = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val ahead = usual.delta >= 0
    val even = abs(usual.delta) < EVEN_STEPS
    val headline = when {
        even -> stringResource(R.string.fork_home_usual_even, weekday)
        ahead -> stringResource(R.string.fork_home_usual_ahead, numbers.format(usual.delta), weekday)
        else -> stringResource(R.string.fork_home_usual_behind, numbers.format(-usual.delta), weekday)
    }
    val container = if (ahead || even) colors.primaryContainer else colors.secondaryContainer
    val ink = if (ahead || even) colors.onPrimaryContainer else colors.onSecondaryContainer
    Surface(shape = MaterialTheme.shapes.large, color = container, contentColor = ink, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                if (ahead) R.drawable.ic_fork_home_trending_up else R.drawable.ic_fork_home_trending_down,
                polygon = MaterialShapes.Pentagon,
                container = if (ahead || even) colors.primary else colors.secondary,
                content = if (ahead || even) colors.onPrimary else colors.onSecondary,
                size = 48.dp,
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(stringResource(R.string.fork_home_usual_title), style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.8f))
                Text(headline, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.fork_home_usual_detail, numbers.format(usual.usual), time),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun StatGrid(state: TodayState) {
    val colors = MaterialTheme.colorScheme
    val none = stringResource(R.string.fork_home_no_value)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                R.drawable.ic_distance, MaterialShapes.Cookie9Sided, colors.primaryContainer, colors.onPrimaryContainer,
                value = state.distance, label = stringResource(R.string.fork_home_distance), modifier = Modifier.weight(1f),
            )
            StatTile(
                R.drawable.ic_calories, MaterialShapes.Clover4Leaf, colors.tertiaryContainer, colors.onTertiaryContainer,
                value = state.calories, label = stringResource(R.string.fork_home_calories), modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                R.drawable.ic_clock, MaterialShapes.Sunny, colors.secondaryContainer, colors.onSecondaryContainer,
                value = state.activeHours?.toString() ?: none,
                label = stringResource(R.string.fork_home_active_hours),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                R.drawable.ic_star_filled, MaterialShapes.SoftBurst, colors.tertiary, colors.onTertiary,
                value = if (state.goal > 0) pluralStringResource(R.plurals.days_with_count, state.streak, state.streak) else none,
                label = stringResource(R.string.fork_home_streak),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** When the goal falls at a usual pace, and how far off the best day is. Empty when neither applies. */
@Composable
private fun AimRow(state: TodayState) {
    val colors = MaterialTheme.colorScheme
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val eta = state.goalEta?.takeIf { !state.reached }
    val best = state.bestBefore
    if (eta == null && best == null) return
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (eta != null) {
            StatTile(
                R.drawable.ic_target, MaterialShapes.Cookie6Sided, colors.primaryContainer, colors.onPrimaryContainer,
                value = stringResource(R.string.fork_home_eta_value, eta),
                label = stringResource(R.string.fork_home_eta_label),
                modifier = Modifier.weight(1f),
            )
        }
        if (best != null) {
            val beaten = state.steps > best
            StatTile(
                R.drawable.ic_trophy, MaterialShapes.Sunny,
                if (beaten) colors.tertiary else colors.tertiaryContainer,
                if (beaten) colors.onTertiary else colors.onTertiaryContainer,
                value = if (beaten) stringResource(R.string.fork_home_best_new) else numbers.format(best - state.steps + 1),
                label = if (beaten) stringResource(R.string.fork_home_best_previous, numbers.format(best))
                else stringResource(R.string.fork_home_best_to_go, numbers.format(best)),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatTile(
    @DrawableRes icon: Int,
    polygon: RoundedPolygon,
    container: Color,
    content: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxHeight(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp)) {
            ShapeBadge(icon, polygon = polygon, container = container, content = content, size = 40.dp)
            Spacer(Modifier.height(14.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun TrendTile(trend: TodayStats.Trend) {
    val colors = MaterialTheme.colorScheme
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val up = trend.avg7 >= trend.avg30
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                R.drawable.ic_progress, polygon = MaterialShapes.Gem,
                container = colors.secondaryContainer, content = colors.onSecondaryContainer, size = 40.dp,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.fork_home_trend_title), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Text(numbers.format(trend.avg7), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                Text(
                    stringResource(R.string.fork_home_trend_detail, numbers.format(trend.avg30)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (up) colors.primaryContainer else colors.secondaryContainer,
                contentColor = if (up) colors.onPrimaryContainer else colors.onSecondaryContainer,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(if (up) R.drawable.ic_fork_home_trending_up else R.drawable.ic_fork_home_trending_down),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fork_home_trend_percent, trend.percent), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
