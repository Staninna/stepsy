@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.common.pressedGroupShape
import com.nvllz.stepsy.ui.rememberNotificationAsk
import com.nvllz.stepsy.ui.rememberStepsAsk
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.TrackingAccess
import com.nvllz.stepsy.util.TrackingAccess.Ask
import kotlinx.coroutines.launch

/** A setup step the user skipped that still costs steps. The id is upstream's dismissal key. */
enum class SetupGap(val id: String) { ACTIVITY("activity"), BATTERY("battery"), NOTIFICATIONS("notifications") }

private fun missingGaps(ctx: Context): List<SetupGap> = buildList {
    if (!TrackingAccess.hasStepSensor(ctx)) return@buildList
    if (TrackingAccess.stepPermissionMissing(ctx)) add(SetupGap.ACTIVITY)
    if (!TrackingAccess.batteryExempt(ctx)) add(SetupGap.BATTERY)
    if (TrackingAccess.notificationPermissionMissing(ctx)) add(SetupGap.NOTIFICATIONS)
}

/** Upstream's setup card at the top of settings: permissions still missing, each one tap away. */
@Composable
fun ForkSetupGaps() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dismissed by prefsState({ AppPreferences.setupCardDismissedFlow() }, { AppPreferences.setupCardDismissed })
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val gaps = remember(tick, dismissed) {
        missingGaps(ctx).filter { it == SetupGap.ACTIVITY || it.id !in dismissed }
    }
    var shown by remember { mutableStateOf(gaps) }
    if (gaps.isNotEmpty()) shown = gaps

    val askSteps = rememberStepsAsk { result ->
        if (result == Ask.BLOCKED) TrackingAccess.open(ctx, TrackingAccess.appSettingsIntent(ctx))
        tick++
    }
    val askNotifications = rememberNotificationAsk { result ->
        if (result == Ask.BLOCKED) {
            TrackingAccess.open(ctx, TrackingAccess.notificationSettingsIntent(ctx), TrackingAccess.appSettingsIntent(ctx))
        }
        tick++
    }
    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    AnimatedVisibility(
        visible = gaps.isNotEmpty(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        SetupGapsCard(
            gaps = shown,
            onFix = { gap ->
                when (gap) {
                    SetupGap.ACTIVITY -> askSteps()
                    SetupGap.BATTERY -> TrackingAccess.launchFirst(TrackingAccess.batteryIntents(ctx)) { battery.launch(it) }
                    SetupGap.NOTIFICATIONS -> askNotifications()
                }
            },
            onDismiss = { gap ->
                scope.launch {
                    AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.SETUP_CARD_DISMISSED] = dismissed + gap.id }
                }
            },
        )
    }
}

/** The card itself: a tertiary-tinted group, one row per gap. */
@Composable
fun SetupGapsCard(gaps: List<SetupGap>, onFix: (SetupGap) -> Unit, onDismiss: (SetupGap) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        gaps.forEachIndexed { i, gap ->
            val touches = remember { MutableInteractionSource() }
            val shape = pressedGroupShape(i, gaps.size, touches)
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.fillMaxWidth().clip(shape).clickable(touches, LocalIndication.current, role = Role.Button) { onFix(gap) },
            ) {
                Row(
                    Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShapeBadge(
                        when (gap) {
                            SetupGap.ACTIVITY -> R.drawable.ic_activity
                            SetupGap.BATTERY -> R.drawable.ic_battery
                            SetupGap.NOTIFICATIONS -> R.drawable.ic_notifications_active
                        },
                        polygon = MaterialShapes.SoftBurst,
                        container = MaterialTheme.colorScheme.tertiary,
                        content = MaterialTheme.colorScheme.onTertiary,
                        size = 40.dp,
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                when (gap) {
                                    SetupGap.ACTIVITY -> R.string.onboarding_card_activity_title
                                    SetupGap.BATTERY -> R.string.onboarding_card_battery_title
                                    SetupGap.NOTIFICATIONS -> R.string.section_notifications
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            stringResource(
                                when (gap) {
                                    SetupGap.ACTIVITY -> R.string.onboarding_steps_body
                                    SetupGap.BATTERY -> R.string.onboarding_card_battery_summary
                                    SetupGap.NOTIFICATIONS -> R.string.onboarding_reminders_summary
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (gap == SetupGap.NOTIFICATIONS) {
                        IconButton(onClick = { onDismiss(gap) }) {
                            Icon(
                                painterResource(R.drawable.ic_x),
                                stringResource(R.string.onboarding_card_dismiss),
                                Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}
