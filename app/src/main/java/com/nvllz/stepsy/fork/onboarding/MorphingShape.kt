@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.material3.toPath
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** A [Morph] frozen at [progress], scaled to fill the bounds it is drawn in. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        val bounds = path.getBounds()
        if (bounds.width <= 0f || bounds.height <= 0f) return Outline.Generic(path)
        val matrix = Matrix()
        matrix.scale(size.width / bounds.width, size.height / bounds.height)
        matrix.translate(-bounds.left, -bounds.top)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/**
 * A filled shape that morphs to [polygon] with a spring whenever it changes, and turns a little
 * on the way so the change reads as motion rather than a swap.
 */
@Composable
fun MorphingShape(
    polygon: RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    var from by remember { mutableStateOf(polygon) }
    var to by remember { mutableStateOf(polygon) }
    val progress = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(polygon) {
        if (polygon === to) return@LaunchedEffect
        from = to
        to = polygon
        progress.snapTo(0f)
        val target = turn.value + 45f
        coroutineScope {
            launch { turn.animateTo(target, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
            progress.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
        }
    }
    val morph = remember(from, to) { Morph(from, to) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.matchParentSize()
                .rotate(turn.value)
                .clip(MorphShape(morph, progress.value.coerceIn(0f, 1f)))
                .background(color),
        )
        content()
    }
}
