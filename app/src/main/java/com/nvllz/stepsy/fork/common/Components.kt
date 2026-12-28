@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.common

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon

/** An icon on an Expressive shape (cookie, clover, sunny...). The shape carries the color, the icon sits centered. */
@Composable
fun ShapeBadge(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    polygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 44.dp,
) {
    Box(
        modifier.size(size).clip(polygon.toShape()).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(size * 0.48f))
    }
}

/** Small uppercase-free section heading above a group of cards, Android 16 style. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/**
 * A segmented group: items stacked with 2dp gaps, big corners at the ends of the group and small
 * ones between, as in Android 16's settings. Call [GroupScope.item] for each row.
 */
@Composable
fun Group(modifier: Modifier = Modifier, content: GroupScope.() -> Unit) {
    val scope = GroupScope().apply(content)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        scope.items.forEachIndexed { i, item -> item(i, scope.items.size) }
    }
}

class GroupScope {
    internal val items = mutableListOf<@Composable (index: Int, count: Int) -> Unit>()

    /** A plain row with the group's background and this position's corners, which round while it is pressed. */
    fun item(onClick: (() -> Unit)? = null, onClickLabel: String? = null, content: @Composable ColumnScope.() -> Unit) = pressable { shape, touches ->
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().clip(shape).let {
                if (onClick != null) it.clickable(touches, LocalIndication.current, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick) else it
            },
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), content = content)
        }
    }

    /** A row whose drawing is fully custom; it gets this position's shape. */
    fun custom(content: @Composable (Shape) -> Unit) {
        items += { i, count -> content(groupShape(i, count)) }
    }

    /** A custom row that reacts to touch: hand the interaction source to its clickable, the shape follows it. */
    fun pressable(content: @Composable (Shape, MutableInteractionSource) -> Unit) {
        items += { i, count ->
            val touches = remember { MutableInteractionSource() }
            content(pressedGroupShape(i, count, touches), touches)
        }
    }
}

private val GroupBig = 24.dp
private val GroupSmall = 4.dp
private val GroupPressed = 16.dp

fun groupShape(index: Int, count: Int): Shape {
    val top = if (index == 0) GroupBig else GroupSmall
    val bottom = if (index == count - 1) GroupBig else GroupSmall
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** [groupShape] that moves all its corners to one size while [touches] reports a press. */
@Composable
fun pressedGroupShape(index: Int, count: Int, touches: InteractionSource): Shape {
    val pressed by touches.collectIsPressedAsState()
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val top by animateDpAsState(if (pressed) GroupPressed else if (index == 0) GroupBig else GroupSmall, spec, label = "rowTop")
    val bottom by animateDpAsState(if (pressed) GroupPressed else if (index == count - 1) GroupBig else GroupSmall, spec, label = "rowBottom")
    // The spring may swing past the small corner.
    val t = top.coerceAtLeast(0.dp)
    val b = bottom.coerceAtLeast(0.dp)
    return RoundedCornerShape(topStart = t, topEnd = t, bottomStart = b, bottomEnd = b)
}

/** Runs [action] with the short tick of a switch that flips. */
@Composable
fun withToggleHaptic(action: (Boolean) -> Unit): (Boolean) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { on ->
        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        action(on)
    }
}

/** A settings-style row: optional shaped icon, title, summary, trailing content. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    @DrawableRes icon: Int? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            ShapeBadge(
                icon,
                size = 40.dp,
                polygon = MaterialShapes.Circle,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

/** A number with a label under it, sized for stat grids. */
@Composable
fun StatValue(value: String, label: String, modifier: Modifier = Modifier, emphasis: Boolean = false) {
    Column(modifier) {
        Text(
            value,
            style = if (emphasis) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            maxLines = 1,
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}
