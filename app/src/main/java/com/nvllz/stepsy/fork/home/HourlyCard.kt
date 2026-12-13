@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.util.Util
import java.text.NumberFormat

/**
 * The day's steps per hour: rounded bars (the running hour in tertiary) or a cumulative line, with
 * a connected toggle between the two. Tapping an hour shows its value.
 */
@Composable
internal fun HourlyCard(
    hourly: HourlyData?,
    loading: Boolean,
    line: Boolean,
    goal: Int,
    onLine: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val ctx = LocalContext.current
    val numbers = remember { NumberFormat.getIntegerInstance() }
    fun hourLabel(slot: Int) = Util.timeLabel(ctx, ((hourly?.firstHour ?: 0) + slot) * 60)

    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.chart_view_hourly),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                ChartModeToggle(line, onLine)
            }
            val info = when {
                hourly == null -> null
                selected != null -> {
                    val slot = selected!!.coerceIn(0, hourly.slots.lastIndex)
                    if (line) stringResource(R.string.fork_home_hourly_total, numbers.format(hourly.slots.take(slot + 1).sum()), hourLabel(slot + 1))
                    else stringResource(R.string.fork_home_hourly_selected, hourLabel(slot), hourLabel(slot + 1), numbers.format(hourly.slots[slot]))
                }
                line -> stringResource(R.string.fork_home_hourly_hint_line)
                else -> stringResource(R.string.fork_home_hourly_hint)
            }
            if (info != null) {
                AnimatedContent(info, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "hourlyInfo") { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(148.dp), contentAlignment = Alignment.Center) {
                when {
                    loading -> LoadingIndicator(Modifier.size(48.dp))
                    hourly == null -> Text(
                        stringResource(R.string.hourly_no_data_day),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> HourlyChart(
                        hourly = hourly,
                        line = line,
                        goal = goal,
                        selected = selected,
                        onSelect = { selected = if (selected == it) null else it },
                    )
                }
            }
            if (hourly != null && !loading) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    for (k in 0 until 4) {
                        Text(
                            hourLabel(k * 6),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartModeToggle(line: Boolean, onLine: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        val bars = stringResource(R.string.fork_home_chart_bars)
        val lineLabel = stringResource(R.string.fork_home_chart_line)
        val toggleColors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ToggleButton(
            checked = !line,
            onCheckedChange = { onLine(false) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            colors = toggleColors,
            modifier = Modifier.semantics { contentDescription = bars },
        ) {
            Icon(painterResource(R.drawable.ic_chart_bar), contentDescription = null, modifier = Modifier.size(20.dp))
        }
        ToggleButton(
            checked = line,
            onCheckedChange = { onLine(true) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = toggleColors,
            modifier = Modifier.semantics { contentDescription = lineLabel },
        ) {
            Icon(painterResource(R.drawable.ic_chart_line), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun HourlyChart(hourly: HourlyData, line: Boolean, goal: Int, selected: Int?, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 200f)) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slots = hourly.slots
    val count = slots.size
    val lastSlot = hourly.currentSlot ?: (count - 1)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(148.dp)
            .pointerInput(count, rtl) {
                detectTapGestures { pos ->
                    val x = if (rtl) size.width - pos.x else pos.x
                    val slot = (x / size.width * count).toInt().coerceIn(0, count - 1)
                    if (slot <= lastSlot) onSelect(slot)
                }
            },
    ) {
        val slotWidth = size.width / count
        fun xOf(slot: Float) = if (rtl) size.width - slot * slotWidth else slot * slotWidth
        if (!line) {
            val barWidth = slotWidth * 0.64f
            val max = (slots.maxOrNull() ?: 0).coerceAtLeast(1)
            for (i in 0 until count) {
                val future = i > lastSlot
                val value = slots[i]
                val full = size.height * value / max * reveal.value
                val h = if (future) barWidth else maxOf(full, barWidth)
                val color = when {
                    future -> colors.surfaceContainerHighest
                    value == 0 -> colors.surfaceContainerHighest
                    i == hourly.currentSlot -> colors.tertiary
                    else -> colors.primary
                }.let { if (selected != null && selected != i && !future && value > 0) it.copy(alpha = 0.38f) else it }
                val left = xOf(i + 0.5f) - barWidth / 2
                drawRoundRect(
                    color,
                    topLeft = Offset(left, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2),
                )
            }
        } else {
            val cumulative = IntArray(count + 1).also { for (i in 0 until count) it[i + 1] = it[i] + slots[i] }
            val total = cumulative[lastSlot + 1]
            val max = maxOf(total, goal).coerceAtLeast(1) * 1.08f
            fun yOf(v: Int) = size.height - size.height * v / max * reveal.value
            if (goal > 0) {
                val y = yOf(goal)
                drawLine(
                    colors.outline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f * density,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * density, 6f * density)),
                )
            }
            val path = Path().apply {
                moveTo(xOf(0f), yOf(0))
                for (i in 1..lastSlot + 1) lineTo(xOf(i.toFloat()), yOf(cumulative[i]))
            }
            val area = Path().apply {
                addPath(path)
                lineTo(xOf((lastSlot + 1).toFloat()), size.height)
                lineTo(xOf(0f), size.height)
                close()
            }
            drawPath(area, colors.primary.copy(alpha = 0.14f))
            drawPath(path, colors.primary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val dot = selected?.coerceAtMost(lastSlot) ?: hourly.currentSlot
            if (dot != null) {
                val center = Offset(xOf(dot + 1f), yOf(cumulative[dot + 1]))
                drawCircle(colors.surfaceContainer, radius = 7.dp.toPx(), center = center)
                drawCircle(if (selected != null) colors.primary else colors.tertiary, radius = 5.dp.toPx(), center = center)
            }
        }
    }
}
