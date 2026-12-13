@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.ui.components.ToastMessage
import com.nvllz.stepsy.ui.components.ToastState
import kotlinx.coroutines.delay

/**
 * Drop-in for upstream's ToastHost, same parameters and the same [ToastState], so every
 * `LocalToast.current.show(...)` caller keeps working. Shows the message as an inverse-surface
 * pill with a shaped icon that springs up from the bottom; tap to dismiss.
 */
@Composable
fun ForkToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val message = state.current
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message

    LaunchedEffect(message?.id) {
        if (message != null) {
            delay(message.durationMs)
            if (state.current?.id == message.id) state.dismiss()
        }
    }

    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(motion.fastSpatialSpec()) { it } + scaleIn(motion.fastSpatialSpec(), initialScale = 0.8f) +
            fadeIn(motion.fastEffectsSpec()),
        exit = slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier.padding(bottom = state.bottomOffset),
    ) {
        AnimatedContent(
            targetState = last,
            transitionSpec = {
                (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.9f))
                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.BottomCenter,
            label = "forkToast",
        ) { shown ->
            if (shown != null) ForkToast(shown, onClick = state::dismiss)
        }
    }
}

@Composable
internal fun ForkToast(message: ToastMessage, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (icon, polygon) = when (message.kind) {
        ToastKind.SUCCESS -> R.drawable.ic_check to MaterialShapes.Cookie9Sided
        ToastKind.ERROR -> R.drawable.ic_x to MaterialShapes.Burst
        ToastKind.INFO -> R.drawable.ic_info to MaterialShapes.Circle
    }
    val (badge, badgeInk) = when (message.kind) {
        ToastKind.SUCCESS -> colors.inversePrimary to colors.inverseSurface
        ToastKind.ERROR -> colors.errorContainer to colors.onErrorContainer
        ToastKind.INFO -> colors.inverseOnSurface.copy(alpha = 0.16f) to colors.inverseOnSurface
    }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .widthIn(max = 420.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(icon, polygon = polygon, container = badge, content = badgeInk, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Text(message.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
