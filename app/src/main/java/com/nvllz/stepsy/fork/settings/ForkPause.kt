@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Pause options as a bottom sheet, for the quick settings tile and the home screen. Same
 * parameters as TileDialogActivity's own host, so the activity keeps its pause logic and results.
 */
@Composable
fun ForkPauseDialogHost(
    onDismiss: () -> Unit,
    onPauseForMinutes: (Int) -> Unit,
    onPauseIndefinitely: () -> Unit,
    onPauseUntil: (hour: Int, minute: Int, now: Calendar) -> Unit,
) {
    val ctx = LocalContext.current
    var customAt by rememberSaveable { mutableLongStateOf(0L) }
    var sheetOpen by remember { mutableStateOf(customAt == 0L) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // A programmatic hide must not count as the user dismissing: that finishes the activity.
    var handled by remember { mutableStateOf(false) }

    if (sheetOpen) {
        ModalBottomSheet(onDismissRequest = { if (!handled) onDismiss() }, sheetState = sheetState, contentWindowInsets = { WindowInsets(0) }) {
            PauseOptionsContent(
                resumeAt = { minutes ->
                    val cal = Calendar.getInstance()
                    Util.timeLabel(ctx, cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) + minutes)
                },
                onPauseForMinutes = onPauseForMinutes,
                onPauseIndefinitely = onPauseIndefinitely,
                onCustomTime = {
                    handled = true
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        customAt = System.currentTimeMillis()
                        sheetOpen = false
                    }
                },
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
    }

    if (customAt != 0L) {
        val now = remember(customAt) { Calendar.getInstance().apply { timeInMillis = customAt } }
        ForkTimePickerDialog(
            title = stringResource(R.string.resume_at_time),
            initialHour = now.get(Calendar.HOUR_OF_DAY),
            initialMinute = (now.get(Calendar.MINUTE) + 1).coerceAtMost(59),
            onConfirm = { h, m -> onPauseUntil(h, m, now) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun PauseOptionsContent(
    resumeAt: (minutes: Int) -> String,
    onPauseForMinutes: (Int) -> Unit,
    onPauseIndefinitely: () -> Unit,
    onCustomTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                R.drawable.ic_pause,
                polygon = MaterialShapes.Cookie4Sided,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                size = 56.dp,
            )
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.pause_step_counting), style = MaterialTheme.typography.headlineSmall)
        }
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val options = listOf(30 to R.string.pause_30_minutes, 60 to R.string.pause_1_hour, 120 to R.string.pause_2_hours)
            options.forEachIndexed { i, (minutes, label) ->
                val big = 24.dp
                val small = 6.dp
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) big else small,
                    bottomStart = if (i == 0) big else small,
                    topEnd = if (i == options.lastIndex) big else small,
                    bottomEnd = if (i == options.lastIndex) big else small,
                )
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(shape)
                        .clickable(role = Role.Button) { onPauseForMinutes(minutes) },
                ) {
                    Column(Modifier.heightIn(min = 88.dp).padding(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.Center) {
                        Text(stringResource(label), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.fork_pause_until, resumeAt(minutes)),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
        Button(
            onClick = onPauseIndefinitely,
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.MediumContentPadding,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = ButtonDefaults.MediumContainerHeight),
        ) {
            Icon(painterResource(R.drawable.ic_pause), null, Modifier.size(ButtonDefaults.MediumIconSize))
            Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
            Text(stringResource(R.string.pause_indefinitely), style = MaterialTheme.typography.titleMedium)
        }
        FilledTonalButton(
            onClick = onCustomTime,
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.MediumContentPadding,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = ButtonDefaults.MediumContainerHeight),
        ) {
            Icon(painterResource(R.drawable.ic_clock), null, Modifier.size(ButtonDefaults.MediumIconSize))
            Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
            Text(stringResource(R.string.pause_custom_time), style = MaterialTheme.typography.titleMedium)
        }
    }
}
