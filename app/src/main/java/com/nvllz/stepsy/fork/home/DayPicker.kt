@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nvllz.stepsy.fork.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.ui.monthTitle
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Seven days, each a small progress ring under its weekday letter; tap one to view it. */
@Composable
internal fun WeekStrip(state: TodayState, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val locale = Locale.getDefault()
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        state.week.forEach { date ->
            DayCell(
                date = date,
                steps = state.totals[date] ?: 0,
                goal = state.goals.on(date),
                selected = date == state.day,
                isToday = date == state.today,
                enabled = date <= state.today && date >= minOf(state.minDate, state.today),
                label = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                onClick = { onSelect(date) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    steps: Int,
    goal: Int,
    selected: Boolean,
    isToday: Boolean,
    enabled: Boolean,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ring: Dp = 40.dp,
) {
    val colors = MaterialTheme.colorScheme
    val met = goal > 0 && steps >= goal && enabled
    val background by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f),
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "dayCell",
    )
    val numbers = NumberFormat.getIntegerInstance()
    val description = stringResource(
        R.string.fork_home_day_description,
        date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + date.dayOfMonth,
        numbers.format(steps),
    )
    Column(
        modifier
            .padding(horizontal = 2.dp)
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            }
            .padding(vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
        }
        Box(Modifier.size(ring), contentAlignment = Alignment.Center) {
            if (met) {
                Box(Modifier.size(ring).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.tertiaryContainer))
            } else if (enabled) {
                CircularProgressIndicator(
                    progress = { if (goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.size(ring - 4.dp),
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                    strokeWidth = 4.dp,
                    gapSize = 2.dp,
                )
            }
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isToday || selected) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    met -> colors.onTertiaryContainer
                    isToday -> colors.primary
                    else -> colors.onSurface
                },
            )
        }
    }
}

/** A month of days as rings, with month paging, inside a bottom sheet. */
@Composable
internal fun CalendarSheet(state: TodayState, onSelect: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        CalendarSheetContent(state, onSelect, Modifier.navigationBarsPadding())
    }
}

@Composable
internal fun CalendarSheetContent(state: TodayState, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var monthIndex by rememberSaveable { mutableStateOf(state.day.year * 12 + state.day.monthValue - 1) }
    val month = YearMonth.of(monthIndex / 12, monthIndex % 12 + 1)
    val first = YearMonth.from(minOf(state.minDate, state.today))
    val last = YearMonth.from(state.today)
    val locale = Locale.getDefault()

    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                monthTitle(month.year, month.monthValue),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            IconButton(onClick = { monthIndex-- }, enabled = month > first) {
                Icon(painterResource(R.drawable.ic_fork_home_chevron_left), stringResource(R.string.fork_home_previous_month))
            }
            IconButton(onClick = { monthIndex++ }, enabled = month < last) {
                Icon(painterResource(R.drawable.ic_fork_home_chevron_right), stringResource(R.string.fork_home_next_month))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            (0L until 7L).forEach { i ->
                Text(
                    state.firstDayOfWeek.plus(i).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            month,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
            },
            label = "calendarMonth",
        ) { shown ->
            MonthGrid(shown, state, onSelect)
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, state: TodayState, onSelect: (LocalDate) -> Unit) {
    val start = month.atDay(1)
    val lead = ((start.dayOfWeek.value - state.firstDayOfWeek.value) + 7) % 7
    val cells = lead + month.lengthOfMonth()
    val rows = (cells + 6) / 7
    val lower = minOf(state.minDate, state.today)
    Column {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val index = r * 7 + c - lead
                    if (index < 0 || index >= month.lengthOfMonth()) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = start.plusDays(index.toLong())
                        DayCell(
                            date = date,
                            steps = state.totals[date] ?: 0,
                            goal = state.goals.on(date),
                            selected = date == state.day,
                            isToday = date == state.today,
                            enabled = date <= state.today && date >= lower,
                            label = null,
                            onClick = { onSelect(date) },
                            modifier = Modifier.weight(1f),
                            ring = 38.dp,
                        )
                    }
                }
            }
        }
    }
}
