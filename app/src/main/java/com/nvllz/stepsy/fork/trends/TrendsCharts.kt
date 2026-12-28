@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.trends

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.data.Goals
import com.nvllz.stepsy.fork.data.TrendStats
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Rounded bar chart with an optional dashed goal line. A value below 0 means no data and draws a
 * dot. [onSelect] makes bars tappable; [selected] and [highlight] draw in the tertiary color.
 */
@Composable
fun BarChart(
    values: List<Long>,
    labels: List<String>,
    goal: Int,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    highlight: Int? = null,
    emphasized: Int? = null,
    showValues: Boolean = false,
    chartHeight: Dp = 168.dp,
    description: String? = null,
    labelBackground: Color = MaterialTheme.colorScheme.surfaceContainer,
    onSelect: ((Int) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reveal = remember(values) { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(values) { reveal.animateTo(1f, spec) }
    val n = values.size.coerceAtLeast(1)
    val maxValue = maxOf(values.maxOrNull() ?: 0L, if (goal > 0) goal.toLong() else 0L, 1L)

    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(chartHeight)
                .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
                .then(
                    if (onSelect != null) Modifier.pointerInput(n, rtl) {
                        detectTapGestures { o ->
                            val slot = size.width.toFloat() / n
                            val i = (o.x / slot).toInt().coerceIn(0, n - 1)
                            onSelect(if (rtl) n - 1 - i else i)
                        }
                    } else Modifier,
                ),
        ) {
            val top = if (showValues) 18.dp.toPx() else 10.dp.toPx()
            val h = size.height - top
            val slot = size.width / n
            val barW = minOf(slot * 0.62f, 40.dp.toPx())
            val minBar = 6.dp.toPx()
            if (goal > 0) {
                val y = size.height - h * goal / maxValue
                drawLine(
                    cs.tertiary, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                )
            }
            val tops = FloatArray(values.size)
            values.forEachIndexed { idx, v ->
                val i = if (rtl) n - 1 - idx else idx
                val cx = slot * (i + 0.5f)
                if (v < 0) {
                    drawCircle(cs.outlineVariant, radius = 3.dp.toPx(), center = Offset(cx, size.height - 3.dp.toPx()))
                    return@forEachIndexed
                }
                val bh = if (v == 0L) minBar / 2 else maxOf(minBar, h * v / maxValue) * reveal.value
                tops[idx] = size.height - bh
                val color = when {
                    idx == selected || idx == highlight -> cs.tertiary
                    goal <= 0 || v >= goal -> cs.primary
                    else -> cs.primary.copy(alpha = 0.42f)
                }
                drawRoundRect(
                    color,
                    topLeft = Offset(cx - barW / 2, size.height - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(minOf(barW / 2, bh / 2)),
                )
            }
            if (showValues) values.forEachIndexed { idx, v ->
                if (v <= 0) return@forEachIndexed
                val i = if (rtl) n - 1 - idx else idx
                val cx = slot * (i + 0.5f)
                val t = measurer.measure(StatsFormat.compact(v), valueStyle)
                val pad = 3.dp.toPx()
                val tl = Offset(cx - t.size.width / 2f, tops[idx] - t.size.height - 3.dp.toPx())
                drawRoundRect(
                    labelBackground, topLeft = Offset(tl.x - pad, tl.y),
                    size = Size(t.size.width + 2 * pad, t.size.height.toFloat()), cornerRadius = CornerRadius(t.size.height / 2f),
                )
                drawText(t, topLeft = tl)
            }
        }
        Spacer(Modifier.height(6.dp))
        val every = if (labels.size > 12) 2 else 1
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(
                    if (i % every == 0) l else "",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == emphasized || i == selected) cs.onSurface else cs.onSurfaceVariant,
                    fontWeight = if (i == emphasized || i == selected) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (goal > 0) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(20.dp).height(2.dp)) {
                    drawLine(
                        cs.tertiary, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = size.height,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.fork_trends_goal, StatsFormat.int(goal)), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}

/**
 * A month as a calendar heatmap. Goal days take the cookie shape in primary; other days get
 * tonal circles by how close they came.
 */
@Composable
fun HeatCalendar(
    start: LocalDate,
    end: LocalDate,
    days: Map<LocalDate, Int>,
    goals: Goals,
    today: LocalDate,
    firstDow: DayOfWeek,
    weekdayLetters: List<String>,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val best = days.values.maxOrNull() ?: 0
    val goalShape = MaterialShapes.Cookie9Sided.toShape()
    val lead = (start.dayOfWeek.value - firstDow.value + 7) % 7
    val cells: List<LocalDate?> = List(lead) { null } + generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TrendStats.fromFirstDay(weekdayLetters, firstDow).forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val d = week.getOrNull(c)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val steps = days[d] ?: -1
                            val heat = TrendStats.heat(steps, goals.on(d), best)
                            val future = d.isAfter(today)
                            val (shape, bg, fg) = when {
                                future -> Triple(CircleShape as Shape, Color.Transparent, cs.outline)
                                heat >= 1f -> Triple(goalShape, cs.primary, cs.onPrimary)
                                heat >= 0.5f -> Triple(CircleShape, cs.primaryContainer, cs.onPrimaryContainer)
                                heat > 0f -> Triple(CircleShape, cs.secondaryContainer, cs.onSecondaryContainer)
                                else -> Triple(CircleShape, cs.surfaceContainerHighest, cs.onSurfaceVariant)
                            }
                            Box(
                                Modifier.matchParentSize().clip(shape).background(bg)
                                    .then(if (d == today) Modifier.border(2.dp, cs.tertiary, shape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    d.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    fontWeight = if (heat >= 1f || d == today) FontWeight.Bold else null,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        HeatLegend(goals.current > 0, goalShape)
    }
}

@Composable
private fun HeatLegend(showGoal: Boolean, goalShape: Shape) {
    val cs = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.fork_trends_less), style = style, color = cs.onSurfaceVariant)
        listOf(cs.surfaceContainerHighest, cs.secondaryContainer, cs.primaryContainer).forEach {
            Box(Modifier.size(14.dp).clip(CircleShape).background(it))
        }
        Text(stringResource(R.string.fork_trends_more), style = style, color = cs.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (showGoal) {
            Box(Modifier.size(16.dp).clip(goalShape).background(cs.primary))
            Text(stringResource(R.string.fork_trends_goal_shape), style = style, color = cs.onSurfaceVariant)
        }
    }
}

/** One time-of-day part: its share, label, icon and colors. */
class DayPart(val share: Float, val label: String, @DrawableRes val icon: Int, val color: Color, val onColor: Color)

/** A segmented bar, one segment per part, big round ends and small inner corners. */
@Composable
fun SegmentedBar(parts: List<DayPart>, modifier: Modifier = Modifier, height: Dp = 28.dp) {
    val shown = parts.filter { it.share > 0f }
    Row(modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        shown.forEachIndexed { i, p ->
            val big = height / 2
            val small = 6.dp
            val shape = RoundedCornerShape(
                topStart = if (i == 0) big else small, bottomStart = if (i == 0) big else small,
                topEnd = if (i == shown.lastIndex) big else small, bottomEnd = if (i == shown.lastIndex) big else small,
            )
            Box(Modifier.weight(p.share.coerceAtLeast(0.03f)).height(height).clip(shape).background(p.color))
        }
    }
}

@Composable
fun DayPartLegend(parts: List<DayPart>, percent: (Float) -> String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { p ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(MaterialShapes.Circle.toShape()).background(p.color), contentAlignment = Alignment.Center) {
                            Icon(painterResource(p.icon), null, Modifier.size(20.dp), tint = p.onColor)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(p.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(percent(p.share), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 24 small bars, one per clock hour, the [peak] in primary. */
@Composable
fun HourStrip(totals: LongArray, peak: Int?, is24: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val max = (totals.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val labels = remember(is24) { listOf(0, 6, 12, 18).associateWith { StatsFormat.hour(it, is24) } }
    Canvas(modifier.fillMaxWidth().height(84.dp)) {
        val axis = 16.dp.toPx()
        val h = size.height - axis
        val slot = size.width / 24
        val w = slot - 3.dp.toPx()
        for (hour in 0 until 24) {
            val i = if (rtl) 23 - hour else hour
            val v = totals[hour]
            val bh = maxOf(3.dp.toPx(), h * v / max)
            drawRoundRect(
                if (hour == peak) cs.primary else cs.secondary.copy(alpha = 0.35f),
                topLeft = Offset(slot * i + (slot - w) / 2, h - bh),
                size = Size(w, bh),
                cornerRadius = CornerRadius(w / 2),
            )
        }
        labels.forEach { (hour, text) ->
            val t = measurer.measure(text, style)
            val i = if (rtl) 23 - hour else hour
            val x = (slot * i).coerceAtMost(size.width - t.size.width)
            drawText(t, topLeft = Offset(if (rtl) (x + slot - t.size.width).coerceAtLeast(0f) else x, size.height - t.size.height))
        }
    }
}
