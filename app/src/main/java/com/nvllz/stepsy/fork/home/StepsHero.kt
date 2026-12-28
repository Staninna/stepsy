@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import com.nvllz.stepsy.R
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** Swipe distance that moves the hero to the next or previous day. */
private val SwipeThreshold = 72.dp

/** How much of the finger's way the ring follows when there is no day on that side. */
private const val EDGE_PULL = 0.25f

/**
 * The day's steps inside a large wavy progress ring toward the goal, on an Expressive shape. When
 * the goal is reached the shape morphs from a circle into a cookie and the colors move to tertiary.
 * Tapping the number edits it. The ring follows a horizontal drag; let go past the threshold and it
 * moves a day back or forward ([onSwipe] gets -1/+1), otherwise it springs back.
 */
@Composable
internal fun StepsHero(
    steps: Int,
    goal: Int,
    paused: Boolean,
    newBest: Boolean,
    onEdit: () -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onSwipe: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reached = goal > 0 && steps >= goal
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val progress by animateFloatAsState(
        if (goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f,
        motion.slowSpatialSpec(),
        label = "heroProgress",
    )
    val morphProgress by animateFloatAsState(if (reached) 1f else 0f, motion.slowSpatialSpec(), label = "heroMorph")
    val container by animateColorAsState(
        if (reached) colors.tertiaryContainer else colors.surfaceContainerHigh, motion.slowEffectsSpec(), label = "heroContainer",
    )
    val ring by animateColorAsState(if (reached) colors.tertiary else colors.primary, motion.slowEffectsSpec(), label = "heroRing")
    val ink by animateColorAsState(
        if (reached) colors.onTertiaryContainer else colors.onSurface, motion.slowEffectsSpec(), label = "heroInk",
    )
    val shown by animateIntAsState(steps, motion.slowEffectsSpec(), label = "heroCount")
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided) }
    val path = remember { Path() }
    val numbers = remember { NumberFormat.getIntegerInstance() }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val swipe by rememberUpdatedState(onSwipe)
    val back by rememberUpdatedState(canGoBack)
    val forward by rememberUpdatedState(canGoForward)
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val settle = motion.defaultSpatialSpec<Float>()

    Box(
        modifier
            .widthIn(max = 264.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(rtl) {
                var dragged = 0f
                // Dragging toward the start brings the next day in from the end.
                fun direction() = if ((dragged < 0) != rtl) 1 else -1
                fun open() = if (direction() > 0) forward else back
                fun settleFrom(start: Float) {
                    scope.launch {
                        offset.snapTo(start)
                        offset.animateTo(0f, settle)
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragCancel = { settleFrom(offset.value) },
                    onDragEnd = {
                        if (kotlin.math.abs(dragged) > threshold && open()) {
                            swipe(direction())
                            // The other day comes in from the side it lives on.
                            settleFrom(if (dragged < 0) threshold else -threshold)
                        } else {
                            settleFrom(offset.value)
                        }
                    },
                ) { change, amount ->
                    change.consume()
                    dragged += amount
                    val to = if (open()) dragged else dragged * EDGE_PULL
                    scope.launch { offset.snapTo(to) }
                }
            }
            .graphicsLayer { translationX = offset.value },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            morph.toComposePath(morphProgress, path)
            rotate(morphProgress * 30f) {
                scale(size.width, size.height, pivot = Offset.Zero) {
                    drawPath(path, container)
                }
            }
        }
        if (goal > 0) {
            val strokePx = with(LocalDensity.current) { 12.dp.toPx() }
            val stroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
            CircularWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(0.8f).aspectRatio(1f).clearAndSetSemantics {},
                color = ring,
                trackColor = ring.copy(alpha = 0.16f),
                stroke = stroke,
                trackStroke = stroke,
                amplitude = { p -> if (paused) 0f else WavyProgressIndicatorDefaults.indicatorAmplitude(p) },
                wavelength = 40.dp,
            )
        }
        val label = when {
            paused -> stringResource(R.string.fork_home_paused)
            newBest -> stringResource(R.string.fork_home_best_new)
            reached -> stringResource(R.string.fork_home_goal_reached)
            else -> null
        }
        val percent = if (goal > 0) (steps.toLong() * 100 / goal).toInt() else 0
        val description = if (goal > 0) stringResource(R.string.fork_home_hero_description, numbers.format(steps), percent)
        else numbers.format(steps) + " " + pluralStringResource(R.plurals.steps_word, steps)
        val edit = stringResource(R.string.fork_home_edit_steps)
        Column(
            Modifier
                .fillMaxWidth(0.62f)
                .clip(MaterialTheme.shapes.large)
                .clickable(onClickLabel = edit, role = Role.Button, onClick = onEdit)
                .clearAndSetSemantics { contentDescription = listOfNotNull(description, label).joinToString(", ") }
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (label != null) {
                HeroLabel(
                    when {
                        paused -> R.drawable.ic_pause
                        newBest -> R.drawable.ic_trophy
                        else -> R.drawable.ic_star_filled
                    },
                    label,
                    if (paused) colors.secondary else ring,
                )
            }
            Text(
                numbers.format(shown),
                style = MaterialTheme.typography.displayLargeEmphasized.copy(fontFeatureSettings = "tnum"),
                color = ink,
                maxLines = 1,
                textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 57.sp, stepSize = 1.sp),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                when {
                    goal <= 0 -> pluralStringResource(R.plurals.steps_word, steps)
                    else -> {
                        val laps = com.nvllz.stepsy.ui.components.goalMultiplier(steps, goal)
                        if (laps != null) stringResource(R.string.fork_home_goal_of_laps, numbers.format(goal), laps)
                        else stringResource(R.string.fork_home_goal_of, numbers.format(goal))
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (reached) colors.onTertiaryContainer else colors.onSurfaceVariant,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp),
            )
        }
    }
}

@Composable
private fun HeroLabel(icon: Int, text: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier.padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp),
        )
    }
}

/** Writes the morph at [progress] into [path], in the shapes' unit square. */
internal fun Morph.toComposePath(progress: Float, path: Path): Path {
    path.rewind()
    var first = true
    asCubics(progress).forEach { c ->
        if (first) {
            path.moveTo(c.anchor0X, c.anchor0Y)
            first = false
        }
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
    return path
}
