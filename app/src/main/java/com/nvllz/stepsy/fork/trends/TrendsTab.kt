package com.nvllz.stepsy.fork.trends

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.ReportBounds
import com.nvllz.stepsy.util.ReportData
import com.nvllz.stepsy.util.ReportKind
import com.nvllz.stepsy.util.ReportPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The Trends tab of the fork's home (replaces upstream's Reports screen). Loads its own data from
 * the app context. [contentPadding] carries the insets and the bottom toolbar height.
 */
@Composable
fun TrendsTab(modifier: Modifier = Modifier, contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues()) {
    TrendsRoute(modifier, contentPadding, initial = null)
}

/**
 * Stateful Trends: keeps the chosen period, loads data off the main thread, refreshes on resume
 * and a few seconds after new steps while the period includes today. [initial] is the
 * kind, start and end that [com.nvllz.stepsy.ui.ReportsActivity] parsed from its intent.
 */
@Composable
internal fun TrendsRoute(modifier: Modifier, contentPadding: PaddingValues, initial: Triple<ReportKind, String?, String?>?) {
    val app = LocalContext.current.applicationContext
    var kindName by rememberSaveable { mutableStateOf((initial?.first ?: ReportKind.WEEK).name) }
    var startIso by rememberSaveable { mutableStateOf(initial?.second) }
    var endIso by rememberSaveable { mutableStateOf(initial?.third) }
    var refresh by remember { mutableIntStateOf(0) }
    var base by remember { mutableStateOf<Pair<StatsPrefs, ReportBounds>?>(null) }
    var data by remember { mutableStateOf<TrendsData?>(null) }

    LaunchedEffect(refresh) {
        base = withContext(Dispatchers.IO) { StatsPrefs.load(app) to ReportData.bounds(app) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var paused = false
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) paused = true
            if (e == Lifecycle.Event.ON_RESUME && paused) { paused = false; refresh++ }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val b = base
    val period = b?.let { (prefs, bounds) ->
        periodOf(ReportKind.valueOf(kindName), startIso?.let(LocalDate::parse), endIso?.let(LocalDate::parse), bounds.today, prefs.firstDow)
    }
    val live by rememberUpdatedState(period?.contains(b?.second?.today ?: LocalDate.MIN) == true)
    LaunchedEffect(Unit) {
        AppPreferences.stepsFlow().drop(1).collectLatest {
            if (live) { delay(5_000); refresh++ }
        }
    }
    LaunchedEffect(period, b?.first, refresh) {
        val p = period ?: return@LaunchedEffect
        val (prefs, bounds) = b ?: return@LaunchedEffect
        if (bounds.firstDate == null) return@LaunchedEffect
        data = withContext(Dispatchers.IO) { TrendsLoader.load(app, p, prefs) }
    }

    val state = if (b == null || period == null) null else TrendsState(
        prefs = b.first, firstDate = b.second.firstDate, today = b.second.today, period = period,
        data = data,
    )
    val actions = remember {
        TrendsActions(
            onKind = { k -> kindName = k.name; startIso = null; endIso = null },
            onShift = { dir ->
                currentPeriod(kindName, startIso, endIso, base)?.let { p ->
                    val n = if (dir < 0) p.previous() else p.next()
                    startIso = n.start.toString(); endIso = n.end.toString()
                }
            },
            onCustomRange = { s, e -> kindName = ReportKind.CUSTOM.name; startIso = s.toString(); endIso = e.toString() },
        )
    }
    TrendsScreen(state, actions, modifier, contentPadding)
}

private fun currentPeriod(kind: String, start: String?, end: String?, base: Pair<StatsPrefs, ReportBounds>?): ReportPeriod? {
    val (prefs, bounds) = base ?: return null
    return periodOf(ReportKind.valueOf(kind), start?.let(LocalDate::parse), end?.let(LocalDate::parse), bounds.today, prefs.firstDow)
}

/** The period for a kind and optional dates; without dates, the one containing [today]. */
internal fun periodOf(kind: ReportKind, start: LocalDate?, end: LocalDate?, today: LocalDate, firstDow: DayOfWeek): ReportPeriod =
    if (kind == ReportKind.CUSTOM && start != null && end != null) ReportPeriod(kind, minOf(start, end), maxOf(start, end))
    else ReportPeriod.containing(kind, start ?: today, firstDow)
