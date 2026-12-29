@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.settings

import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.day.GoalHistory
import com.nvllz.stepsy.fork.nudge.EveningNudge
import com.nvllz.stepsy.service.MotionService
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.NotificationChannels
import com.nvllz.stepsy.util.Util
import com.nvllz.stepsy.util.WidgetManager
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** What the daily goal page shows. [nudgeAt] is the minute of the day of the evening nudge. */
data class GoalsState(
    val goal: Int = 10_000,
    val steps: Int = 0,
    val notifyOnGoal: Boolean = true,
    val nudge: Boolean = false,
    val nudgeAt: Int = EveningNudge.DEFAULT_MINUTE,
    val progressInNotification: Boolean = false,
    val liveSupported: Boolean = false,
    val live: Boolean = false,
    val promotionOff: Boolean = false,
    val blocked: Set<String> = emptySet(),
)

/** The step notification's four modes, in the order the sheet lists them. */
enum class StepNotificationMode { OFF, STEPS, PROGRESS, LIVE }

internal class GoalsActions(
    val setGoal: (Int) -> Unit = {},
    val setNotifyOnGoal: (Boolean) -> Unit = {},
    val setNudge: (Boolean) -> Unit = {},
    val setNudgeAt: (Int) -> Unit = {},
    val sendSample: () -> Unit = {},
    val setStepNotification: (StepNotificationMode) -> Unit = {},
    val openChannel: (String) -> Unit = {},
)

internal enum class GoalsSheet { Custom, NudgeTime, StepNotification, Channels }

private val CHANNELS_GOAL = NotificationChannels.GOAL
private val CHANNELS_REMINDERS = NotificationChannels.REMINDERS
private val CHANNEL_STEPS = MotionService.STEP_CHANNEL_ID
private val CHANNEL_LIVE = MotionService.LIVE_UPDATE_CHANNEL_ID

/** Daily goal page, wired to [AppPreferences]. Hooked from DailyGoalsActivity. */
@Composable
fun ForkDailyGoalsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val goal by prefsState({ AppPreferences.dailyGoalTargetFlow() }, { AppPreferences.dailyGoalTarget })
    val steps by prefsState({ AppPreferences.stepsFlow() }, { AppPreferences.steps })
    val notify by prefsState({ AppPreferences.dailyGoalNotificationFlow() }, { AppPreferences.dailyGoalNotification })
    val progress by prefsState({ AppPreferences.dailyGoalNotificationProgressbarFlow() }, { AppPreferences.dailyGoalNotificationProgressbar })
    val nudge by prefsState({ AppPreferences.encouragingNotificationsFlow() }, { AppPreferences.encouragingNotifications })
    val nudgeAt by prefsState({ EveningNudge.minuteFlow() }, { EveningNudge.minute })
    val live by prefsState({ AppPreferences.liveNotificationFlow() }, { AppPreferences.liveNotification })

    val liveSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
    fun readBlocked() = listOf(CHANNELS_GOAL, CHANNELS_REMINDERS, CHANNEL_STEPS, CHANNEL_LIVE)
        .filter { NotificationChannels.isBlocked(ctx, it) }.toSet()
    var blocked by remember { mutableStateOf(readBlocked()) }
    var promotionOff by remember { mutableStateOf(liveSupported && !NotificationChannels.canPromote(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                blocked = readBlocked()
                promotionOff = liveSupported && !NotificationChannels.canPromote(ctx)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun push(showProgress: Boolean, target: Int) {
        ctx.startService(Intent(ctx, MotionService::class.java).apply {
            action = "UPDATE_NOTIFICATION"
            putExtra("show_progressbar", showProgress)
            putExtra("daily_target", target)
        })
    }

    fun openChannel(channel: String) {
        NotificationChannels.ensureAll(ctx)
        NotificationChannels.open(ctx, channel)
    }

    val state = GoalsState(
        goal = goal,
        steps = steps,
        notifyOnGoal = notify,
        nudge = nudge,
        nudgeAt = nudgeAt,
        progressInNotification = progress,
        liveSupported = liveSupported,
        live = live,
        promotionOff = promotionOff,
        blocked = blocked,
    )
    val liveOff = CHANNEL_STEPS in blocked

    val actions = GoalsActions(
        setGoal = { value ->
            scope.launch {
                AppPreferences.dailyGoalTarget = value
                GoalHistory.sync(ctx.applicationContext, value) // now, or it counts from the day the app opens next
                push(progress, value)
                WidgetManager.updateAllWidgets(ctx)
            }
        },
        setNotifyOnGoal = { on ->
            if (on && CHANNELS_GOAL in blocked) openChannel(CHANNELS_GOAL)
            else scope.launch { AppPreferences.dailyGoalNotification = on }
        },
        setNudge = { on ->
            if (on && CHANNELS_REMINDERS in blocked) openChannel(CHANNELS_REMINDERS)
            else scope.launch {
                AppPreferences.encouragingNotifications = on
                EveningNudge.schedule(ctx.applicationContext)
            }
        },
        setNudgeAt = { minute -> scope.launch { EveningNudge.setMinute(ctx.applicationContext, minute) } },
        sendSample = {
            if (CHANNELS_REMINDERS in blocked) openChannel(CHANNELS_REMINDERS)
            else EveningNudge.sample(ctx.applicationContext, steps, goal)
        },
        setStepNotification = { mode ->
            when (mode) {
                StepNotificationMode.OFF -> openChannel(CHANNEL_STEPS)
                StepNotificationMode.STEPS, StepNotificationMode.PROGRESS -> {
                    val showProgress = mode == StepNotificationMode.PROGRESS
                    scope.launch {
                        AppPreferences.liveNotification = false
                        AppPreferences.dailyGoalNotificationProgressbar = showProgress
                        push(showProgress, AppPreferences.dailyGoalTarget)
                    }
                    if (liveOff) openChannel(CHANNEL_STEPS)
                }
                StepNotificationMode.LIVE -> {
                    scope.launch {
                        // The progress setting stays: it is what the notification shows between walks.
                        AppPreferences.liveNotification = true
                        push(progress, AppPreferences.dailyGoalTarget)
                    }
                    when {
                        liveOff -> openChannel(CHANNEL_STEPS)
                        CHANNEL_LIVE in blocked -> openChannel(CHANNEL_LIVE)
                        promotionOff -> NotificationChannels.openPromotion(ctx)
                    }
                }
            }
        },
        openChannel = ::openChannel,
    )

    DailyGoalsContent(state, actions, onBack)
}

@Composable
internal fun DailyGoalsContent(
    state: GoalsState,
    actions: GoalsActions,
    onBack: () -> Unit,
    initialSheet: GoalsSheet? = null,
) {
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf(initialSheet) }
    val close = { sheet = null }
    val s: (Int) -> String = ctx::getString
    val liveOff = CHANNEL_STEPS in state.blocked
    val liveMode = state.liveSupported && state.live
    val mode = when {
        liveOff -> StepNotificationMode.OFF
        liveMode -> StepNotificationMode.LIVE
        state.progressInNotification -> StepNotificationMode.PROGRESS
        else -> StepNotificationMode.STEPS
    }

    ForkPage(stringResource(R.string.fork_settings_daily_goal), onBack) {
        GoalHero(state.goal, state.steps, onEdit = { sheet = GoalsSheet.Custom })
        val presets = Util.GOAL_PRESETS
        val options = presets.map { v ->
            ChoiceOption(v, if (v == 0) s(R.string.goal_preset_off) else Util.formatShortSteps(v.toLong(), ctx))
        } + ChoiceOption(-1, s(R.string.goal_preset_custom))
        ConnectedChoice(
            options,
            selected = if (state.goal in presets) state.goal else -1,
            onSelect = { if (it < 0) sheet = GoalsSheet.Custom else actions.setGoal(it) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            uncheckedContainer = MaterialTheme.colorScheme.surfaceContainer,
        )

        AnimatedVisibility(state.goal > 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column {
                SectionTitle(s(R.string.section_goal_alerts))
                Group {
                    toggle(
                        s(R.string.daily_goal_notification),
                        if (CHANNELS_GOAL in state.blocked) s(R.string.channel_blocked) else s(R.string.channel_goal_desc),
                        R.drawable.ic_speakerphone,
                        checked = state.notifyOnGoal,
                        onCheckedChange = actions.setNotifyOnGoal,
                    )
                    toggle(
                        s(R.string.fork_nudge),
                        s(if (CHANNELS_REMINDERS in state.blocked) R.string.channel_blocked else R.string.fork_nudge_summary),
                        R.drawable.ic_notify,
                        checked = state.nudge,
                        onCheckedChange = actions.setNudge,
                    )
                    if (state.nudge) {
                        link(s(R.string.fork_nudge_time), Util.timeLabel(ctx, state.nudgeAt), R.drawable.ic_clock) { sheet = GoalsSheet.NudgeTime }
                        link(s(R.string.encouraging_sample), icon = R.drawable.ic_notifications_active, onClick = actions.sendSample)
                    }
                }
            }
        }

        SectionTitle(s(R.string.section_notifications))
        Group {
            link(
                s(R.string.step_notification_title),
                s(
                    when {
                        liveOff -> R.string.live_notification_off
                        liveMode && state.promotionOff -> R.string.channel_blocked
                        liveMode && CHANNEL_LIVE in state.blocked -> R.string.channel_blocked
                        liveMode -> R.string.live_walk_description
                        state.progressInNotification -> R.string.live_steps_progress
                        else -> R.string.live_steps_only
                    },
                ),
                R.drawable.ic_progress,
            ) { sheet = GoalsSheet.StepNotification }
            link(s(R.string.notification_settings_row), s(R.string.notification_settings_summary), R.drawable.ic_settings) {
                sheet = GoalsSheet.Channels
            }
        }
    }

    when (sheet) {
        GoalsSheet.Custom -> NumberSheet(
            title = s(R.string.daily_goal_target),
            inputs = listOf(NumberInput(if (state.goal > 0) state.goal.toString() else "", ctx.resources.getQuantityString(R.plurals.steps_word, 2))),
            placeholder = s(R.string.daily_goal_hint),
            isValid = { it[0].take(6).toIntOrNull() != null },
            onConfirm = { close(); actions.setGoal(it[0].take(6).toInt()) },
            onDismiss = close,
        )
        GoalsSheet.NudgeTime -> ForkTimePickerDialog(
            title = s(R.string.fork_nudge),
            initialHour = state.nudgeAt / 60,
            initialMinute = state.nudgeAt % 60,
            onConfirm = { hour, minute -> close(); actions.setNudgeAt(hour * 60 + minute) },
            onDismiss = close,
        )
        GoalsSheet.StepNotification -> ChoiceSheet(
            s(R.string.step_notification_title),
            buildList {
                add(StepNotificationMode.OFF to s(R.string.live_notification_off))
                add(StepNotificationMode.STEPS to s(R.string.live_steps_only))
                add(StepNotificationMode.PROGRESS to s(R.string.live_steps_progress))
                if (state.liveSupported) add(StepNotificationMode.LIVE to s(R.string.live_notification_title))
            },
            mode,
            { close(); actions.setStepNotification(it) },
            close,
        )
        GoalsSheet.Channels -> {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = close, sheetState = sheetState) {
                ChannelsContent(channelsFor(liveMode), state.blocked, actions.openChannel)
            }
        }
        null -> Unit
    }
}

internal fun channelsFor(liveMode: Boolean): List<Pair<String, Int>> = buildList {
    add(CHANNELS_REMINDERS to R.string.channel_reminders_name)
    add(CHANNEL_STEPS to R.string.notification_category_steps_day)
    add(CHANNELS_GOAL to R.string.records_goal_reached)
    if (liveMode) add(CHANNEL_LIVE to R.string.notification_category_live_update)
}

@Composable
internal fun ChannelsContent(channels: List<Pair<String, Int>>, blocked: Set<String>, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        SheetHeader(stringResource(R.string.notification_settings_row), stringResource(R.string.notification_settings_summary))
        Group {
            channels.forEach { (id, name) ->
                link(
                    ctx.getString(name),
                    if (id in blocked) ctx.getString(R.string.channel_blocked) else null,
                    if (id in blocked) R.drawable.ic_notifications_off else R.drawable.ic_notifications_active,
                    trailing = {
                        Icon(painterResource(R.drawable.ic_fork_settings_open), null, Modifier.size(20.dp))
                    },
                ) { onOpen(id) }
            }
        }
    }
}

/** The goal as a big number beside a wavy ring with today's progress. */
@Composable
private fun GoalHero(goal: Int, steps: Int, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClickLabel = stringResource(R.string.daily_goal_target), role = Role.Button, onClick = onEdit),
    ) {
        AnimatedContent(goal > 0, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "goalHero") { hasGoal ->
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    if (hasGoal) {
                        val p = (steps.toFloat() / goal).coerceIn(0f, 1f)
                        CircularWavyProgressIndicator(
                            progress = { p },
                            modifier = Modifier.size(120.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                        )
                        Text(NumberFormat.getPercentInstance().format(p.toDouble()), style = MaterialTheme.typography.titleLarge)
                    } else {
                        ShapeBadge(
                            R.drawable.ic_target,
                            polygon = MaterialShapes.Sunny,
                            container = MaterialTheme.colorScheme.primary,
                            content = MaterialTheme.colorScheme.onPrimary,
                            size = 104.dp,
                        )
                    }
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    if (hasGoal) {
                        Text(stringResource(R.string.fork_settings_daily_goal), style = MaterialTheme.typography.labelLarge)
                        AnimatedContent(goal, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "goalNumber") { g ->
                            Text(NumberFormat.getIntegerInstance().format(g), style = MaterialTheme.typography.displaySmall, maxLines = 1)
                        }
                        Text(pluralStringResource(R.plurals.steps_word, goal), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.fork_goals_today, NumberFormat.getIntegerInstance().format(steps)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        Text(stringResource(R.string.daily_goal_none), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            ctx.getString(R.string.fork_goals_none_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
