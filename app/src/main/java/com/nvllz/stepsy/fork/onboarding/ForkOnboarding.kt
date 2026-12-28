@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.onboarding

import android.app.Activity
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.graphics.shapes.RoundedPolygon
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.settings.BodyUnits
import com.nvllz.stepsy.fork.settings.ChoiceOption
import com.nvllz.stepsy.fork.settings.ConnectedChoice
import com.nvllz.stepsy.fork.settings.NumberInput
import com.nvllz.stepsy.fork.settings.NumberSheet
import com.nvllz.stepsy.fork.settings.link
import com.nvllz.stepsy.fork.settings.prefsState
import com.nvllz.stepsy.ui.bodyHeightText
import com.nvllz.stepsy.ui.bodyStepLengthText
import com.nvllz.stepsy.ui.bodyWeightDialogInitial
import com.nvllz.stepsy.ui.bodyWeightText
import com.nvllz.stepsy.ui.bodyWeightToKg
import com.nvllz.stepsy.ui.components.LocalToast
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.ui.rememberNotificationAsk
import com.nvllz.stepsy.ui.rememberStepsAsk
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.BackupImport
import com.nvllz.stepsy.util.TrackingAccess
import com.nvllz.stepsy.util.TrackingAccess.Ask
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat

enum class OnboardingStep { WELCOME, STEPS, POCKET, BODY, GOAL }

enum class RestoreState { IDLE, BUSY, DONE, INVALID, FAILED }

/** Everything the onboarding pages show. [stepsAsk] and the battery fields follow upstream's flow. */
internal data class OnboardingState(
    val sequence: List<OnboardingStep> = OnboardingStep.entries,
    val index: Int = 0,
    val hasSensor: Boolean = true,
    val restore: RestoreState = RestoreState.IDLE,
    val restoredRows: Int = 0,
    val steps: Int = 0,
    val canTrack: Boolean = false,
    val stepsAsk: Ask? = null,
    val batteryExempt: Boolean = false,
    val batteryTried: Boolean = false,
    val batteryRoute: Int = -1,
    val imperial: Boolean = false,
    val heightCm: Int = 175,
    val weightKg: Float = 70f,
    val stepLengthCm: Float = 72.6f,
    val goal: Int = 10_000,
    val askNotifications: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    val notificationsOn: Boolean = false,
    val notificationsBlocked: Boolean = false,
) {
    val step: OnboardingStep get() = sequence[index.coerceIn(0, sequence.lastIndex)]
}

internal class OnboardingActions(
    val back: () -> Unit = {},
    val next: () -> Unit = {},
    val skipAll: () -> Unit = {},
    val restore: () -> Unit = {},
    val allowSteps: () -> Unit = {},
    val openAppSettings: () -> Unit = {},
    val allowBattery: () -> Unit = {},
    val setUnitSystem: (String) -> Unit = {},
    val setHeight: (Int) -> Unit = {},
    val setWeight: (Float) -> Unit = {},
    val setGoal: (Int) -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val openNotificationSettings: () -> Unit = {},
)

private fun sequenceFor(ctx: android.content.Context): List<OnboardingStep> = buildList {
    add(OnboardingStep.WELCOME)
    if (TrackingAccess.hasStepSensor(ctx)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(OnboardingStep.STEPS)
        add(OnboardingStep.POCKET)
    }
    add(OnboardingStep.BODY)
    add(OnboardingStep.GOAL)
}

/**
 * First-run setup, same steps and permission flow as upstream's OnboardingFlow, with the same
 * parameters so MainActivity's call is a one-line hook.
 */
@Composable
fun ForkOnboarding(
    steps: Int,
    canTrack: Boolean,
    onTrackingChanged: () -> Unit,
    onDataRestored: () -> Unit,
    onFinished: () -> Unit,
) {
    val ctx = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val sequence = remember { sequenceFor(ctx) }
    var index by rememberSaveable { mutableIntStateOf(0) }

    var finishing by remember { mutableStateOf(false) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(finishing) {
        if (finishing) {
            onFinished()
            fade.animateTo(0f, tween(280))
        }
    }
    fun next() {
        if (index >= sequence.lastIndex) finishing = true else index++
    }

    var stepsAsk by rememberSaveable { mutableStateOf<Ask?>(null) }
    var notificationsAsk by rememberSaveable { mutableStateOf<Ask?>(null) }
    var batteryTried by rememberSaveable { mutableStateOf(false) }
    var batteryRoute by rememberSaveable { mutableIntStateOf(-1) }
    var restore by rememberSaveable { mutableStateOf(RestoreState.IDLE) }
    var restoredRows by rememberSaveable { mutableIntStateOf(0) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val batteryExempt = remember(tick) { TrackingAccess.batteryExempt(ctx) }
    val notificationsOn = remember(tick) { !TrackingAccess.notificationPermissionMissing(ctx) }

    val askSteps = rememberStepsAsk { result ->
        stepsAsk = result
        onTrackingChanged()
    }
    val askNotifications = rememberNotificationAsk { result ->
        notificationsAsk = result
        tick++
    }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    fun importFrom(uri: Uri) {
        restore = RestoreState.BUSY
        scope.launch {
            val result = withContext(Dispatchers.IO + NonCancellable) {
                BackupImport.importAndClear(ctx, uri, repushService = canTrack)
            }
            when (result) {
                is BackupImport.Result.Imported -> {
                    restoredRows = result.rows
                    restore = RestoreState.DONE
                    onDataRestored()
                }
                is BackupImport.Result.Failed -> restore = RestoreState.FAILED
                is BackupImport.Result.Unsupported -> {
                    restore = RestoreState.IDLE
                    toast.show(ctx.getString(R.string.import_unsupported), ToastKind.ERROR)
                }
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                when (withContext(Dispatchers.IO) { BackupImport.detectFormat(ctx, uri) }) {
                    BackupImport.Format.INVALID -> restore = RestoreState.INVALID
                    BackupImport.Format.UNSUPPORTED -> toast.show(ctx.getString(R.string.import_unsupported), ToastKind.ERROR)
                    else -> if (withContext(Dispatchers.IO) { BackupImport.hasHistory(ctx) }) pendingImport = uri else importFrom(uri)
                }
            }
        }
    }

    BackHandler(enabled = index > 0 && !finishing) { index-- }

    val height by prefsState({ AppPreferences.heightFlow() }, { AppPreferences.height })
    val weight by prefsState({ AppPreferences.weightFlow() }, { AppPreferences.weight })
    val system by prefsState({ AppPreferences.unitSystemFlow() }, { AppPreferences.unitSystem })
    val stepLength by prefsState({ AppPreferences.stepLengthFlow() }, { AppPreferences.stepLength })
    val goal by prefsState({ AppPreferences.dailyGoalTargetFlow() }, { AppPreferences.dailyGoalTarget })

    fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch { AppPreferences.dataStore.edit { block(it) } }
    }

    val state = OnboardingState(
        sequence = sequence,
        index = index,
        hasSensor = TrackingAccess.hasStepSensor(ctx),
        restore = restore,
        restoredRows = restoredRows,
        steps = steps,
        canTrack = canTrack,
        stepsAsk = stepsAsk,
        batteryExempt = batteryExempt,
        batteryTried = batteryTried,
        batteryRoute = batteryRoute,
        imperial = system == Util.UnitSystem.IMPERIAL,
        heightCm = height,
        weightKg = weight,
        stepLengthCm = stepLength,
        goal = goal,
        notificationsOn = notificationsOn,
        notificationsBlocked = notificationsAsk == Ask.BLOCKED,
    )
    val actions = OnboardingActions(
        back = { if (index > 0) index-- },
        next = ::next,
        skipAll = { finishing = true },
        restore = { picker.launch(BackupImport.pickerIntent()) },
        allowSteps = askSteps,
        openAppSettings = { TrackingAccess.open(ctx, TrackingAccess.appSettingsIntent(ctx)) },
        allowBattery = {
            batteryTried = true
            batteryRoute = TrackingAccess.launchFirst(TrackingAccess.batteryIntents(ctx)) { batteryLauncher.launch(it) }
        },
        setUnitSystem = { v -> edit { it[AppPreferences.PreferenceKeys.UNIT_SYSTEM] = v } },
        setHeight = { cm -> edit { it[AppPreferences.PreferenceKeys.HEIGHT] = cm.toString() } },
        setWeight = { kg -> edit { it[AppPreferences.PreferenceKeys.WEIGHT] = kg.toString() } },
        setGoal = { v -> edit { it[AppPreferences.PreferenceKeys.DAILY_GOAL_TARGET] = v } },
        allowNotifications = askNotifications,
        openNotificationSettings = {
            TrackingAccess.open(ctx, TrackingAccess.notificationSettingsIntent(ctx), TrackingAccess.appSettingsIntent(ctx))
        },
    )

    Box(Modifier.graphicsLayer { alpha = fade.value }) {
        OnboardingContent(state, actions)
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.import_warning_title)) },
            text = { Text(stringResource(R.string.import_warning_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    importFrom(uri)
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

private class PageLook(val polygon: RoundedPolygon, val icon: Int)

@Composable
private fun lookFor(step: OnboardingStep): Pair<PageLook, Pair<Color, Color>> {
    val cs = MaterialTheme.colorScheme
    return when (step) {
        OnboardingStep.WELCOME -> PageLook(MaterialShapes.Cookie9Sided, R.drawable.ic_steps) to (cs.primaryContainer to cs.onPrimaryContainer)
        OnboardingStep.STEPS -> PageLook(MaterialShapes.Clover4Leaf, R.drawable.ic_activity) to (cs.tertiaryContainer to cs.onTertiaryContainer)
        OnboardingStep.POCKET -> PageLook(MaterialShapes.Pill, R.drawable.ic_battery) to (cs.secondaryContainer to cs.onSecondaryContainer)
        OnboardingStep.BODY -> PageLook(MaterialShapes.Pentagon, R.drawable.ic_height) to (cs.primaryContainer to cs.onPrimaryContainer)
        OnboardingStep.GOAL -> PageLook(MaterialShapes.Sunny, R.drawable.ic_target) to (cs.tertiaryContainer to cs.onTertiaryContainer)
    }
}

@Composable
internal fun OnboardingContent(state: OnboardingState, actions: OnboardingActions, initialSheet: Int = 0) {
    val compact = LocalConfiguration.current.screenHeightDp < 700
    val (look, colors) = lookFor(state.step)
    val container by androidx.compose.animation.animateColorAsState(colors.first, MaterialTheme.motionScheme.slowEffectsSpec(), label = "heroColor")
    val progress by animateFloatAsState(
        (state.index + 1f) / state.sequence.size,
        MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "pageProgress",
    )

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(state.index > 0, enter = fadeIn(), exit = fadeOut()) {
                IconButton(onClick = actions.back) {
                    Icon(
                        painterResource(R.drawable.ic_fork_settings_back),
                        stringResource(androidx.appcompat.R.string.abc_action_bar_up_description),
                    )
                }
            }
            LinearWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            TextButton(onClick = actions.skipAll, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.onboarding_skip_setup))
            }
        }

        MorphingShape(
            look.polygon,
            container,
            Modifier.padding(start = 24.dp, top = if (compact) 4.dp else 16.dp).size(if (compact) 88.dp else 128.dp),
        ) {
            AnimatedContent(look.icon, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "heroIcon") { icon ->
                Icon(painterResource(icon), null, tint = colors.second, modifier = Modifier.size(if (compact) 40.dp else 56.dp))
            }
        }

        AnimatedContent(
            targetState = state.step,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                slideInHorizontally(tween(300)) { dir * it / 3 } + fadeIn(tween(300)) togetherWith
                    slideOutHorizontally(tween(300)) { -dir * it / 3 } + fadeOut(tween(200))
            },
            label = "onboardingPage",
        ) { page ->
            when (page) {
                OnboardingStep.WELCOME -> WelcomePage(state, actions, compact)
                OnboardingStep.STEPS -> StepsPage(state, actions, compact)
                OnboardingStep.POCKET -> PocketPage(state, actions)
                OnboardingStep.BODY -> BodyPage(state, actions, initialSheet)
                OnboardingStep.GOAL -> GoalPage(state, actions, initialSheet)
            }
        }
    }
}

/** Page body that scrolls, with the buttons pinned under it above the navigation bar. */
@Composable
private fun Page(body: @Composable ColumnScope.() -> Unit, buttons: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp), content = body)
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = buttons,
        )
    }
}

@Composable
private fun PageText(label: String, title: String, body: String) {
    Column(Modifier.padding(horizontal = 24.dp).semantics(mergeDescendants = true) { }) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 6.dp).semantics { heading() })
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp, bottom = 20.dp),
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
    )
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.MediumContentPadding,
        modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
    ) { Text(text, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun SecondaryAction(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(text) }
}

/** A check on a shape when on, an empty outline shape when off. */
@Composable
private fun StatusMark(on: Boolean) {
    val description = stringResource(if (on) R.string.onboarding_status_on else R.string.onboarding_status_off)
    val fill by androidx.compose.animation.animateColorAsState(
        if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "statusFill",
    )
    MorphingShape(
        if (on) MaterialShapes.Cookie4Sided else MaterialShapes.Circle,
        fill,
        Modifier.size(32.dp).semantics { contentDescription = description },
    ) {
        if (on) Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun WelcomePage(state: OnboardingState, actions: OnboardingActions, compact: Boolean) {
    val ctx = LocalContext.current
    Page(
        body = {
            Column(Modifier.padding(horizontal = 24.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(stringResource(R.string.app_name), style = if (compact) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium)
                Text(
                    stringResource(R.string.onboarding_welcome_headline_b),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
            FeatureGrid()
            Spacer(Modifier.height(16.dp))
            if (!state.hasSensor) Note(stringResource(R.string.onboarding_no_sensor))
            Group(Modifier.padding(top = 8.dp)) {
                val done = state.restore == RestoreState.DONE
                link(
                    ctx.getString(if (done) R.string.onboarding_restore_done_title else R.string.onboarding_restore_title),
                    when (state.restore) {
                        RestoreState.BUSY -> ctx.getString(R.string.onboarding_restore_busy)
                        RestoreState.DONE -> ctx.resources.getQuantityString(R.plurals.onboarding_restore_result, state.restoredRows, state.restoredRows)
                        RestoreState.INVALID -> ctx.getString(R.string.import_invalid_file)
                        RestoreState.FAILED -> ctx.getString(R.string.cannot_open_file)
                        RestoreState.IDLE -> ctx.getString(R.string.onboarding_restore_summary).replace("\n", "")
                    },
                    R.drawable.ic_import,
                    enabled = state.restore != RestoreState.BUSY,
                    trailing = { if (done) StatusMark(true) },
                    onClick = if (done) null else actions.restore,
                )
            }
        },
        buttons = {
            PrimaryAction(stringResource(R.string.onboarding_get_started), actions.next, enabled = state.restore != RestoreState.BUSY)
        },
    )
}

@Composable
private fun FeatureGrid() {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        Triple(R.drawable.ic_offline, R.string.onboarding_welcome_point_offline, MaterialShapes.Cookie6Sided),
        Triple(R.drawable.ic_battery, R.string.onboarding_welcome_point_battery, MaterialShapes.Clover4Leaf),
        Triple(R.drawable.ic_auto_backups, R.string.onboarding_welcome_point_backups, MaterialShapes.Pentagon),
        Triple(R.drawable.ic_timeline, R.string.onboarding_welcome_point_pressure, MaterialShapes.Sunny),
    )
    val containers = listOf(cs.primary to cs.onPrimary, cs.tertiary to cs.onTertiary, cs.secondary to cs.onSecondary, cs.primary to cs.onPrimary)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, (icon, label, shape) ->
                    val i = row * 2 + col
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = cs.surfaceContainer,
                        modifier = Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { },
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            ShapeBadge(icon, polygon = shape, container = containers[i].first, content = containers[i].second, size = 40.dp)
                            Text(
                                stringResource(label),
                                style = MaterialTheme.typography.titleSmall,
                                minLines = 2,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepsPage(state: OnboardingState, actions: OnboardingActions, compact: Boolean) {
    val ctx = LocalContext.current
    val granted = state.canTrack
    val blocked = state.stepsAsk == Ask.BLOCKED
    val denied = state.stepsAsk == Ask.DENIED
    Page(
        body = {
            PageText(
                stringResource(R.string.fork_onboarding_steps_label),
                stringResource(R.string.onboarding_steps_title),
                stringResource(R.string.onboarding_steps_body),
            )
            Group {
                link(
                    ctx.getString(R.string.fork_onboarding_steps_label),
                    ctx.getString(
                        when {
                            granted -> R.string.onboarding_steps_on
                            blocked -> R.string.onboarding_steps_blocked
                            denied -> R.string.onboarding_steps_denied
                            else -> R.string.onboarding_steps_idle
                        },
                    ),
                    R.drawable.ic_activity,
                    trailing = { StatusMark(granted) },
                    onClick = when {
                        granted -> null
                        blocked -> actions.openAppSettings
                        else -> actions.allowSteps
                    },
                )
            }
            AnimatedVisibility(granted, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                TodayCount(state.steps, compact)
            }
            when {
                granted -> Note(stringResource(R.string.onboarding_steps_note_on))
                blocked -> Note(stringResource(R.string.onboarding_steps_note_blocked))
                denied -> Note(stringResource(R.string.onboarding_steps_note_denied))
            }
        },
        buttons = {
            when {
                granted -> PrimaryAction(stringResource(R.string.onboarding_continue), actions.next)
                blocked -> {
                    PrimaryAction(stringResource(R.string.onboarding_continue), actions.next)
                    SecondaryAction(stringResource(R.string.onboarding_open_settings), actions.openAppSettings)
                }
                denied -> {
                    PrimaryAction(stringResource(R.string.onboarding_continue), actions.next)
                    SecondaryAction(stringResource(R.string.onboarding_ask_again), actions.allowSteps)
                }
                else -> {
                    PrimaryAction(stringResource(R.string.onboarding_allow), actions.allowSteps)
                    SecondaryAction(stringResource(R.string.onboarding_not_now), actions.next)
                }
            }
        },
    )
}

@Composable
private fun TodayCount(steps: Int, compact: Boolean) {
    val shown by animateIntAsState(steps, tween(400), label = "todayCount")
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.label_today), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    NumberFormat.getIntegerInstance().format(shown.toLong()),
                    style = if (compact) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    pluralStringResource(R.plurals.steps_word, steps),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PocketPage(state: OnboardingState, actions: OnboardingActions) {
    val ctx = LocalContext.current
    Page(
        body = {
            PageText(
                stringResource(R.string.onboarding_pocket_label),
                stringResource(R.string.onboarding_pocket_title),
                stringResource(R.string.onboarding_pocket_body),
            )
            Group {
                link(
                    ctx.getString(R.string.onboarding_pocket_row),
                    ctx.getString(if (state.batteryExempt) R.string.onboarding_pocket_on else R.string.onboarding_pocket_off),
                    R.drawable.ic_battery,
                    trailing = { StatusMark(state.batteryExempt) },
                    onClick = if (state.batteryExempt) null else actions.allowBattery,
                )
            }
            when {
                state.batteryExempt -> Note(stringResource(R.string.onboarding_pocket_note_on))
                state.batteryTried && state.batteryRoute < 0 -> Note(stringResource(R.string.onboarding_pocket_note_none))
                state.batteryTried && state.batteryRoute > 0 -> Note(stringResource(R.string.onboarding_pocket_note_manual))
                state.batteryTried -> Note(stringResource(R.string.onboarding_pocket_note_tried))
            }
        },
        buttons = {
            when {
                state.batteryExempt -> PrimaryAction(stringResource(R.string.onboarding_continue), actions.next)
                state.batteryTried -> {
                    PrimaryAction(stringResource(R.string.onboarding_continue), actions.next)
                    SecondaryAction(stringResource(R.string.onboarding_ask_again), actions.allowBattery)
                }
                else -> {
                    PrimaryAction(stringResource(R.string.onboarding_allow), actions.allowBattery)
                    SecondaryAction(stringResource(R.string.onboarding_not_now), actions.next)
                }
            }
        },
    )
}

@Composable
private fun BodyPage(state: OnboardingState, actions: OnboardingActions, initialSheet: Int) {
    val ctx = LocalContext.current
    var sheet by rememberSaveable { mutableIntStateOf(initialSheet) }
    val imperial = state.imperial
    val heightUnit = if (imperial) "${stringResource(R.string.unit_ft)}/${stringResource(R.string.unit_in)}" else stringResource(R.string.unit_cm)
    val lengthUnit = stringResource(if (imperial) R.string.unit_in else R.string.unit_cm)
    val weightUnit = stringResource(if (imperial) R.string.unit_lbs else R.string.unit_kg)
    val units = remember(ctx) {
        ctx.resources.getStringArray(R.array.unit_system_values)
            .zip(ctx.resources.getStringArray(R.array.unit_system_entries)) { v, l -> ChoiceOption(v, l) }
    }
    Page(
        body = {
            PageText(
                stringResource(R.string.onboarding_body_label),
                stringResource(R.string.onboarding_body_title),
                stringResource(R.string.onboarding_body_body),
            )
            ConnectedChoice(
                units,
                if (imperial) "imperial" else "metric",
                actions.setUnitSystem,
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                uncheckedContainer = MaterialTheme.colorScheme.surfaceContainer,
            )
            Group {
                link(ctx.getString(R.string.pref_height), bodyHeightText(state.heightCm, imperial, heightUnit), R.drawable.ic_height) { sheet = 1 }
                link(ctx.getString(R.string.pref_weight), bodyWeightText(state.weightKg, imperial, weightUnit), R.drawable.ic_weight) { sheet = 2 }
                link(
                    ctx.getString(R.string.pref_step_length),
                    "~" + bodyStepLengthText(Util.estimatedStepLengthCm(state.heightCm), imperial, lengthUnit),
                    R.drawable.ic_step_length,
                    onClick = null,
                )
            }
            Note(stringResource(R.string.onboarding_body_note))
        },
        buttons = { PrimaryAction(stringResource(R.string.onboarding_continue), actions.next) },
    )

    val close = { sheet = 0 }
    when (sheet) {
        1 -> if (imperial) {
            val (ft, inch) = BodyUnits.feetInches(state.heightCm)
            NumberSheet(
                ctx.getString(R.string.pref_height),
                listOf(NumberInput(ft.toString(), ctx.getString(R.string.unit_ft)), NumberInput(inch.toString(), ctx.getString(R.string.unit_in))),
                isValid = { BodyUnits.imperialHeightValid(it[0], it[1]) },
                onConfirm = { close(); actions.setHeight(BodyUnits.imperialHeightToCm(it[0], it[1])) },
                onDismiss = close,
            )
        } else {
            NumberSheet(
                ctx.getString(R.string.pref_height),
                listOf(NumberInput(state.heightCm.toString(), heightUnit)),
                isValid = { BodyUnits.metricHeightValid(it[0]) },
                onConfirm = { close(); actions.setHeight(it[0].toInt()) },
                onDismiss = close,
            )
        }
        2 -> NumberSheet(
            ctx.getString(R.string.pref_weight),
            listOf(NumberInput(bodyWeightDialogInitial(state.weightKg, imperial), weightUnit)),
            isValid = { BodyUnits.weightValid(it[0], imperial) },
            onConfirm = { close(); actions.setWeight(bodyWeightToKg(it[0], imperial)) },
            onDismiss = close,
        )
    }
}

@Composable
private fun GoalPage(state: OnboardingState, actions: OnboardingActions, initialSheet: Int) {
    val ctx = LocalContext.current
    var custom by rememberSaveable { mutableStateOf(initialSheet == 3) }
    val presets = Util.GOAL_PRESETS
    val options = presets.map { v ->
        ChoiceOption(v, if (v == 0) ctx.getString(R.string.goal_preset_off) else Util.formatShortSteps(v.toLong(), ctx))
    } + ChoiceOption(-1, ctx.getString(R.string.goal_preset_custom))
    val system = if (state.imperial) Util.UnitSystem.IMPERIAL else Util.UnitSystem.METRIC
    val distance = NumberFormat.getNumberInstance().apply {
        maximumFractionDigits = 1
        minimumFractionDigits = 1
    }.format(Util.distanceFor(state.goal, state.stepLengthCm, system).toDouble())
    Page(
        body = {
            PageText(
                stringResource(R.string.onboarding_goal_label),
                stringResource(R.string.onboarding_goal_title),
                stringResource(R.string.onboarding_goal_body),
            )
            ConnectedChoice(
                options,
                if (state.goal in presets) state.goal else -1,
                { if (it < 0) custom = true else actions.setGoal(it) },
                Modifier.padding(horizontal = 16.dp),
                uncheckedContainer = MaterialTheme.colorScheme.surfaceContainer,
            )
            AnimatedVisibility(state.goal > 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                ) {
                    Text(
                        stringResource(
                            R.string.onboarding_goal_preview,
                            distance,
                            stringResource(if (state.imperial) R.string.unit_mi else R.string.unit_km),
                            Util.caloriesFor(state.goal, state.weightKg),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
            if (state.askNotifications) {
                Spacer(Modifier.height(16.dp))
                Group {
                    link(
                        ctx.getString(R.string.section_notifications),
                        ctx.getString(
                            when {
                                state.notificationsOn -> R.string.onboarding_reminders_on
                                state.notificationsBlocked -> R.string.onboarding_reminders_blocked
                                else -> R.string.onboarding_reminders_summary
                            },
                        ),
                        R.drawable.ic_notifications_active,
                        trailing = { StatusMark(state.notificationsOn) },
                        onClick = when {
                            state.notificationsBlocked -> actions.openNotificationSettings
                            state.notificationsOn -> null
                            else -> actions.allowNotifications
                        },
                    )
                }
            }
        },
        buttons = { PrimaryAction(stringResource(R.string.onboarding_done), actions.next) },
    )

    if (custom) {
        NumberSheet(
            ctx.getString(R.string.daily_goal_target),
            listOf(NumberInput(if (state.goal > 0) state.goal.toString() else "")),
            placeholder = ctx.getString(R.string.daily_goal_hint),
            isValid = { it[0].take(6).toIntOrNull() != null },
            onConfirm = { custom = false; actions.setGoal(it[0].take(6).toInt()) },
            onDismiss = { custom = false },
        )
    }
}
