@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.common.walkingTime
import java.text.NumberFormat
import java.time.format.TextStyle
import java.util.Locale

/**
 * The Today tab: how the day is going in one ring and one sentence, its shape in the hour chart,
 * the numbers behind it in one slim row. Stateless: [showCalendar] and [editing] come from the top
 * bar's actions, [onEditing] also opens the editor from the number in the ring.
 */
@Composable
fun TodayScreen(
    state: TodayState,
    actions: TodayActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    showCalendar: Boolean = false,
    onCalendarDismiss: () -> Unit = {},
    editing: Boolean = false,
    onEditing: (Boolean) -> Unit = {},
) {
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
        Spacer(Modifier.height(8.dp))
        StepsHero(
            steps = state.steps,
            goal = state.goal,
            paused = state.paused && state.isToday,
            newBest = state.newBest,
            onEdit = { onEditing(true) },
            canGoBack = state.day > lower,
            canGoForward = state.day < state.today,
            onSwipe = { dir -> actions.onSelectDay(state.day.plusDays(dir.toLong())) },
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 32.dp),
        )
        Spacer(Modifier.height(12.dp))
        UnderRing(state, actions, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 24.dp))
        Spacer(Modifier.height(16.dp))

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.hourlyEnabled) {
                // Keyed by day, so a new day starts without a selected hour and replays the reveal.
                key(state.day) {
                    HourlyCard(
                        hourly = state.hourly,
                        loading = state.loading,
                        line = state.chartLine,
                        goal = state.goal,
                        caption = usualCaption(state),
                        onLine = actions.onChartLine,
                    )
                }
            }
            StatRow(state)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (editing) {
        EditStepsSheet(
            current = state.steps,
            dateLabel = if (state.isToday) stringResource(R.string.label_today) else state.dateLabel,
            onSave = actions.onSaveSteps,
            onDismiss = { onEditing(false) },
        )
    }
    if (showCalendar) {
        CalendarSheet(state, onSelect = { actions.onSelectDay(it); onCalendarDismiss() }, onDismiss = onCalendarDismiss)
    }
}

/** What to know about the day in one sentence; a paused day has the way to go on there instead. */
@Composable
private fun UnderRing(state: TodayState, actions: TodayActions, modifier: Modifier = Modifier) {
    when {
        state.isToday && state.paused -> {
            val height = ButtonDefaults.MediumContainerHeight
            Button(
                onClick = actions.onTogglePause,
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = modifier.heightIn(min = height),
            ) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)))
                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                Text(stringResource(R.string.action_resume), style = ButtonDefaults.textStyleFor(height))
            }
        }
        state.goal <= 0 -> TextButton(onClick = actions.onOpenGoals, modifier = modifier) {
            Icon(painterResource(R.drawable.ic_target), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.fork_home_set_goal))
        }
        else -> Text(
            daySentence(state),
            style = MaterialTheme.typography.titleMediumEmphasized,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
    }
}

@Composable
private fun daySentence(state: TodayState): String {
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val left = state.goal - state.steps
    if (left <= 0) {
        return if (left == 0) stringResource(R.string.fork_home_right_on_goal) else stringResource(R.string.fork_home_past_goal, numbers.format(-left))
    }
    if (!state.isToday) return stringResource(R.string.fork_home_short_of_goal, numbers.format(left))
    val walk = walkingTime(LocalContext.current, left)
    val eta = state.goalEta
    return if (eta == null) stringResource(R.string.fork_home_to_go, numbers.format(left), walk)
    else stringResource(R.string.fork_home_to_go_by, numbers.format(left), walk, eta)
}

/** Today's count against a usual day of this weekday, up to now. A past day names the band. Null without such a day. */
@Composable
private fun usualCaption(state: TodayState): String? {
    val usual = state.usual ?: return if (state.chartLine && state.hourly?.usual != null) {
        stringResource(R.string.fork_home_usual_band, state.day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()))
    } else null
    val numbers = remember { NumberFormat.getIntegerInstance() }
    return stringResource(
        when {
            usual.delta > 0 -> R.string.fork_home_usual_ahead
            usual.delta < 0 -> R.string.fork_home_usual_behind
            else -> R.string.fork_home_usual_even
        },
        numbers.format(usual.usual), state.usualTime, numbers.format(kotlin.math.abs(usual.delta)),
    )
}

@Composable
private fun BlockedCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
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

private class Stat(val icon: Int, val value: String, val label: String)

/** Distance, calories, active hours and streak as one segmented row, or two rows of two when text is large. */
@Composable
private fun StatRow(state: TodayState) {
    val none = stringResource(R.string.fork_home_no_value)
    val stats = listOf(
        Stat(R.drawable.ic_distance, state.distance, stringResource(R.string.fork_home_distance)),
        Stat(R.drawable.ic_calories, state.calories, stringResource(R.string.fork_home_calories)),
        Stat(R.drawable.ic_clock, state.activeHours?.toString() ?: none, stringResource(R.string.fork_home_active_hours)),
        Stat(
            R.drawable.ic_star_filled,
            if (state.goal > 0) pluralStringResource(R.plurals.days_with_count, state.streak, state.streak) else none,
            stringResource(R.string.fork_home_streak),
        ),
    )
    val perRow = if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 340) 2 else 4
    val rows = stats.chunked(perRow)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEachIndexed { c, stat ->
                    fun corner(atRow: Int, atColumn: Int): Dp = if (r == atRow && c == atColumn) 24.dp else 4.dp
                    StatSegment(
                        stat.icon, stat.value, stat.label,
                        RoundedCornerShape(
                            topStart = corner(0, 0), topEnd = corner(0, perRow - 1),
                            bottomStart = corner(rows.lastIndex, 0), bottomEnd = corner(rows.lastIndex, perRow - 1),
                        ),
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatSegment(@DrawableRes icon: Int, value: String, label: String, shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxHeight().semantics(mergeDescendants = true) {}, shape = shape, color = colors.surfaceContainer) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
