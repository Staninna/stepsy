@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nvllz.stepsy.fork.home

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.records.RecordsHolder
import com.nvllz.stepsy.fork.records.RecordsTab
import com.nvllz.stepsy.fork.trends.TrendsHolder
import com.nvllz.stepsy.fork.trends.TrendsTab
import com.nvllz.stepsy.ui.AboutActivity
import com.nvllz.stepsy.ui.DailyGoalsActivity
import com.nvllz.stepsy.ui.SettingsActivity
import com.nvllz.stepsy.ui.components.LocalToast
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.ui.loadChartLine
import com.nvllz.stepsy.ui.saveChartLine
import com.nvllz.stepsy.util.Database
import com.nvllz.stepsy.util.Util
import com.nvllz.stepsy.util.WidgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The home destinations, switched from the bottom toolbar. */
enum class HomeTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    TODAY(R.string.label_today, R.drawable.ic_steps),
    TRENDS(R.string.fork_home_tab_trends, R.drawable.ic_fork_home_trends),
    RECORDS(R.string.fork_home_tab_records, R.drawable.ic_trophy),
}

/** Height the floating toolbar takes at the bottom, on top of the navigation bar inset. */
private val ToolbarSpace = FloatingToolbarDefaults.ContainerSize + FloatingToolbarDefaults.ScreenOffset + 16.dp

/**
 * The fork's home: Today, Trends and Records under one top bar, switched from a floating toolbar.
 * Same parameters as upstream's HomeScreen, so MainActivity's call is a one-line hook. [onOpen]
 * keeps upstream's contract; the milestone argument is always null (the fork has no badges).
 */
@Composable
fun ForkHome(
    steps: Int,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onPauseOptions: () -> Unit,
    onUpdateSteps: (Int) -> Unit,
    stepsBlocked: Boolean = false,
    onFixSteps: () -> Unit = {},
    onOpen: (Class<out Activity>, Int?) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    // Epoch day of the viewed day; -1 follows today.
    var viewed by rememberSaveable { mutableLongStateOf(-1L) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var chartLine by remember { mutableStateOf(loadChartLine(ctx)) }
    var version by remember { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // The tabs to go back through after opening a day or a period from another tab.
    var trail by rememberSaveable { mutableStateOf(listOf<HomeTab>()) }
    val saved = rememberSaveableStateHolder()
    val trends = rememberSaveable(saver = TrendsHolder.Saver) { TrendsHolder() }
    val records = remember { RecordsHolder() }

    val today = Util.logicalToday()
    val day = if (viewed < 0) today else LocalDate.ofEpochDay(viewed).coerceAtMost(today)

    // Fresh numbers right after the first new steps, then at most every five seconds while walking,
    // and every minute without any, since the usual day goes on.
    val liveSteps by rememberUpdatedState(steps)
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                while (true) {
                    delay(60_000)
                    version++
                }
            }
            snapshotFlow { liveSteps }.collect {
                version++
                delay(5_000)
            }
        }
    }
    BackHandler(enabled = trail.isNotEmpty() || tab != HomeTab.TODAY || day != today) {
        val back = trail.lastOrNull()
        if (tab == HomeTab.TODAY) viewed = -1L
        if (back != null || tab != HomeTab.TODAY) tab = back ?: HomeTab.TODAY
        trail = trail.dropLast(1)
    }

    val state = rememberTodayState(steps, paused, stepsBlocked, day, chartLine, version)

    // The phone says so when the goal falls while you look. The first seconds only catch up.
    val goalNow by rememberUpdatedState(state.goals.current)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(2_000)
            var before = liveSteps
            snapshotFlow { liveSteps }.collect { now ->
                if (goalNow in (before + 1)..now) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                before = now
            }
        }
    }

    fun selectDay(d: LocalDate) {
        viewed = if (d >= today) -1L else d.toEpochDay()
    }

    fun goTo(target: HomeTab) {
        if (tab != target) trail = trail + tab
        tab = target
    }

    fun openDay(d: LocalDate) {
        selectDay(d)
        goTo(HomeTab.TODAY)
    }

    fun saveSteps(n: Int) {
        if (day == today) {
            onUpdateSteps(n)
        } else {
            scope.launch {
                withContext(Dispatchers.IO) {
                    val db = Database.getInstance(ctx)
                    val date = day.toString()
                    val previous = db.getSumSteps(date, date)
                    db.addEntry(date, n)
                    val delta = n - previous
                    if (delta != 0 && db.hasSlots(date)) db.addAdjust(date, 24 * 60, delta)
                    WidgetManager.updateAllWidgets(ctx.applicationContext) // the wide ring shows past days
                }
                version++
            }
        }
        toast.show(ctx.getString(R.string.steps_updated), ToastKind.SUCCESS)
    }

    val actions = TodayActions(
        onSelectDay = ::selectDay,
        onTogglePause = onTogglePause,
        onPauseOptions = onPauseOptions,
        onSaveSteps = ::saveSteps,
        onFixSteps = onFixSteps,
        onOpenGoals = { onOpen(DailyGoalsActivity::class.java, null) },
        onChartLine = { line ->
            chartLine = line
            saveChartLine(ctx, line)
        },
    )

    HomeScaffold(
        tab = tab,
        onTab = {
            trail = emptyList()
            tab = it
        },
        title = when (tab) {
            HomeTab.TODAY -> dayTitle(day, today)
            else -> stringResource(tab.label)
        },
        subtitle = if (tab == HomeTab.TODAY) state.dateLabel else null,
        subtitleNote = if (tab == HomeTab.TODAY) state.span else null,
        actions = {
            if (tab == HomeTab.TODAY) {
                AnimatedVisibility(day != today) {
                    IconButton(onClick = { viewed = -1L }) {
                        Icon(painterResource(R.drawable.ic_fork_home_today), stringResource(R.string.fork_home_back_to_today), Modifier.size(24.dp))
                    }
                }
                IconButton(onClick = { showCalendar = true }) {
                    Icon(painterResource(R.drawable.ic_fork_home_calendar), stringResource(R.string.fork_home_pick_day), Modifier.size(24.dp))
                }
            }
            HomeMenu(
                onOpen = onOpen,
                today = if (tab != HomeTab.TODAY) emptyList() else todayMenu(
                    counting = !paused,
                    pausable = day == today,
                    onTogglePause = onTogglePause,
                    onPauseOptions = onPauseOptions,
                    onEdit = { editing = true },
                ),
            )
        },
    ) { shown, padding ->
        saved.SaveableStateProvider(shown) {
            when (shown) {
                HomeTab.TODAY -> TodayScreen(
                    state = state,
                    actions = actions,
                    contentPadding = padding,
                    showCalendar = showCalendar,
                    onCalendarDismiss = { showCalendar = false },
                    editing = editing,
                    onEditing = { editing = it },
                )
                HomeTab.TRENDS -> TrendsTab(trends, Modifier.fillMaxSize(), padding, ::openDay)
                HomeTab.RECORDS -> RecordsTab(
                    records, Modifier.fillMaxSize(), padding, ::openDay,
                    onOpenPeriod = { kind, date ->
                        trends.open(kind, date)
                        goTo(HomeTab.TRENDS)
                    },
                )
            }
        }
    }
}

@Composable
private fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.label_today)
    today.minusDays(1) -> stringResource(R.string.fork_home_yesterday)
    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
}

private class MenuEntry(@DrawableRes val icon: Int, @StringRes val label: Int, val onClick: () -> Unit)

/** What the Today tab adds to the menu: pausing, for [pausable] today only, and correcting the count. */
private fun todayMenu(
    counting: Boolean,
    pausable: Boolean,
    onTogglePause: () -> Unit,
    onPauseOptions: () -> Unit,
    onEdit: () -> Unit,
): List<MenuEntry> = buildList {
    if (pausable) {
        if (counting) add(MenuEntry(R.drawable.ic_pause, R.string.action_pause, onTogglePause))
        else add(MenuEntry(R.drawable.ic_play, R.string.action_resume, onTogglePause))
        if (counting) add(MenuEntry(R.drawable.ic_clock, R.string.fork_home_pause_options, onPauseOptions))
    }
    add(MenuEntry(R.drawable.ic_fork_home_edit, R.string.fork_home_edit_steps, onEdit))
}

/** Settings as an icon. An overflow menu has [today]'s entries and the rest of upstream's home menu (daily goal, about). */
@Composable
private fun HomeMenu(onOpen: (Class<out Activity>, Int?) -> Unit, today: List<MenuEntry>) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { onOpen(SettingsActivity::class.java, null) }) {
        Icon(painterResource(R.drawable.ic_fork_home_settings), stringResource(R.string.settings), Modifier.size(24.dp))
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_fork_home_more), stringResource(R.string.fork_home_more), Modifier.size(24.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            val always = listOf(
                MenuEntry(R.drawable.ic_target, R.string.fork_home_daily_goal) { onOpen(DailyGoalsActivity::class.java, null) },
                MenuEntry(R.drawable.ic_info, R.string.about_stepsy) { onOpen(AboutActivity::class.java, null) },
            )
            (today + always).forEach { entry ->
                DropdownMenuItem(
                    text = { Text(stringResource(entry.label)) },
                    leadingIcon = { Icon(painterResource(entry.icon), contentDescription = null, modifier = Modifier.size(24.dp)) },
                    onClick = {
                        open = false
                        entry.onClick()
                    },
                )
            }
        }
    }
}

/**
 * Stateless frame of the home: a collapsing top bar per destination, the destination's content
 * and the floating toolbar. [content] gets the padding for the top bar, the system bars and the
 * toolbar.
 */
@Composable
internal fun HomeScaffold(
    tab: HomeTab,
    onTab: (HomeTab) -> Unit,
    title: String,
    subtitle: String?,
    actions: @Composable RowScope.() -> Unit,
    subtitleNote: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable (tab: HomeTab, padding: PaddingValues) -> Unit,
) {
    // One scroll state per destination, so switching tabs doesn't carry a collapsed bar over.
    val behaviors = HomeTab.entries.associateWith { TopAppBarDefaults.exitUntilCollapsedScrollBehavior() }
    val behavior = behaviors.getValue(tab)
    val direction = LocalLayoutDirection.current

    Scaffold(
        modifier = modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(title, maxLines = 1) },
                subtitle = subtitle?.let {
                    {
                        Column {
                            Text(it, maxLines = 1)
                            if (subtitleNote != null) {
                                Text(
                                    subtitleNote,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                actions = actions,
                scrollBehavior = behavior,
            )
        },
    ) { inner ->
        val padding = PaddingValues(
            start = inner.calculateStartPadding(direction),
            end = inner.calculateEndPadding(direction),
            top = inner.calculateTopPadding(),
            bottom = inner.calculateBottomPadding() + ToolbarSpace,
        )
        val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
                label = "homeTab",
            ) { shown -> content(shown, padding) }
            HomeToolbar(
                tab = tab,
                onTab = onTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .offset(y = -FloatingToolbarDefaults.ScreenOffset),
            )
        }
    }
}

@Composable
private fun HomeToolbar(tab: HomeTab, onTab: (HomeTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
    ) {
        HomeTab.entries.forEach { destination ->
            val checked = destination == tab
            val label = stringResource(destination.label)
            ToggleButton(
                checked = checked,
                onCheckedChange = { onTab(destination) },
                colors = ToggleButtonDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = colors.onPrimaryContainer,
                    checkedContainerColor = colors.primary,
                    checkedContentColor = colors.onPrimary,
                ),
                // The label shows only on the checked one; the others carry it as a description.
                modifier = Modifier.heightIn(min = 48.dp).semantics { if (!checked) contentDescription = label },
            ) {
                Icon(painterResource(destination.icon), contentDescription = null, modifier = Modifier.size(24.dp))
                AnimatedVisibility(
                    visible = checked,
                    enter = expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
                    exit = shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    androidx.compose.foundation.layout.Row {
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
