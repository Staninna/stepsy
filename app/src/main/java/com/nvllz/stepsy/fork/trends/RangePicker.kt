@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.util.ReportPeriod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private const val MAX_RANGE_DAYS = 366

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun rememberRangeState(firstDate: LocalDate, today: LocalDate, initial: ReportPeriod?): DateRangePickerState {
    val selectable = remember(firstDate, today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis.utcDate().let { !it.isBefore(firstDate) && !it.isAfter(today) }
            override fun isSelectableYear(year: Int): Boolean = year in firstDate.year..today.year
        }
    }
    return rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.start?.utcMillis(),
        initialSelectedEndDateMillis = initial?.end?.utcMillis(),
        initialDisplayedMonthMillis = (initial?.end ?: today).utcMillis(),
        yearRange = firstDate.year..today.year,
        selectableDates = selectable,
    )
}

/** The picked range, a single day while only the start is picked, or null when nothing is picked. */
private fun DateRangePickerState.picked(): Pair<LocalDate, LocalDate>? {
    val s = selectedStartDateMillis?.utcDate() ?: return null
    val e = selectedEndDateMillis?.utcDate() ?: s
    return s to e
}

/** Material date range picker with 7, 30 and 90 day presets; ranges stop at [MAX_RANGE_DAYS] days. */
@Composable
fun RangePickerDialog(
    firstDate: LocalDate,
    today: LocalDate,
    initial: ReportPeriod?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val state = rememberRangeState(firstDate, today, initial)
    val picked = state.picked()
    val span = picked?.let { (s, e) -> (e.toEpochDay() - s.toEpochDay() + 1).toInt() } ?: 0
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let { (s, e) -> onConfirm(s, e) } }, enabled = span in 1..MAX_RANGE_DAYS) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) {
        RangePickerContent(state, firstDate, today, span, Modifier.weight(1f))
    }
}

@Composable
fun RangePickerContent(state: DateRangePickerState, firstDate: LocalDate, today: LocalDate, span: Int, modifier: Modifier = Modifier) {
    DateRangePicker(
        state = state,
        modifier = modifier,
        title = {
            Column(Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) {
                Text(stringResource(R.string.reports_custom_pick), style = MaterialTheme.typography.labelLarge)
                RangePresets(span, firstDate, today) { days ->
                    val start = maxOf(firstDate, today.minusDays(days - 1L))
                    state.setSelection(start.utcMillis(), today.utcMillis())
                    state.displayedMonthMillis = today.withDayOfMonth(1).utcMillis()
                }
                if (span > MAX_RANGE_DAYS) {
                    Text(
                        stringResource(R.string.fork_trends_range_too_long, MAX_RANGE_DAYS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

@Composable
private fun RangePresets(span: Int, firstDate: LocalDate, today: LocalDate, onPick: (Int) -> Unit) {
    val presets = listOf(7 to R.string.label_7d, 30 to R.string.label_30d, 90 to R.string.label_90d)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        presets.forEachIndexed { i, (days, label) ->
            ToggleButton(
                checked = span == days,
                onCheckedChange = { onPick(days) },
                modifier = Modifier.weight(1f),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    presets.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}
