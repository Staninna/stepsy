package com.nvllz.stepsy.fork.trends

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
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
 * The chosen period and what was loaded for it. The home keeps one next to its tabs, so coming
 * back to Trends has its content at once and lands on the old scroll position. Only the period
 * survives the process.
 */
@Stable
internal class TrendsHolder(kind: ReportKind = ReportKind.WEEK, start: LocalDate? = null, end: LocalDate? = null) {
    var kind by mutableStateOf(kind)
        private set
    var start by mutableStateOf(start)
        private set
    var end by mutableStateOf(end)
        private set
    var base by mutableStateOf<Pair<StatsPrefs, ReportBounds>?>(null)
    var data by mutableStateOf<TrendsData?>(null)

    val period: ReportPeriod?
        get() = base?.let { (prefs, bounds) -> periodOf(kind, start, end, bounds.today, prefs.firstDow) }

    fun choose(kind: ReportKind, start: LocalDate? = null, end: LocalDate? = null) {
        this.kind = kind
        this.start = start
        this.end = end
    }

    /** Goes to the [kind] of period around [date] from another screen, without the old period showing first. */
    fun open(kind: ReportKind, date: LocalDate) {
        choose(kind, date)
        if (data?.period != period) data = null
    }

    fun shift(dir: Int) {
        val p = period ?: return
        val n = if (dir < 0) p.previous() else p.next()
        choose(kind, n.start, n.end)
    }

    companion object {
        val Saver = Saver<TrendsHolder, String>(
            save = { listOf(it.kind.name, it.start?.toString().orEmpty(), it.end?.toString().orEmpty()).joinToString(";") },
            restore = { text ->
                val (kind, start, end) = text.split(";")
                fun date(iso: String) = iso.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                TrendsHolder(ReportKind.valueOf(kind), date(start), date(end))
            },
        )
    }
}

/**
 * The Trends tab of the fork's home (replaces upstream's Reports screen). Loads its own data from
 * the app context into [holder]. [contentPadding] carries the insets and the bottom toolbar
 * height. [onOpenDay] shows one day in full.
 */
@Composable
internal fun TrendsTab(
    holder: TrendsHolder,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onOpenDay: ((LocalDate) -> Unit)? = null,
) = TrendsRoute(holder, modifier, contentPadding, onOpenDay)

/** Trends on its own. [initial] is the kind, start and end that [com.nvllz.stepsy.ui.ReportsActivity] parsed from its intent. */
@Composable
internal fun TrendsRoute(modifier: Modifier, contentPadding: PaddingValues, initial: Triple<ReportKind, String?, String?>?) {
    val holder = rememberSaveable(saver = TrendsHolder.Saver) {
        TrendsHolder(initial?.first ?: ReportKind.WEEK, initial?.second?.let(LocalDate::parse), initial?.third?.let(LocalDate::parse))
    }
    TrendsRoute(holder, modifier, contentPadding, onOpenDay = null)
}

/** Loads off the main thread, again on resume and a few seconds after new steps while the period includes today. */
@Composable
private fun TrendsRoute(holder: TrendsHolder, modifier: Modifier, contentPadding: PaddingValues, onOpenDay: ((LocalDate) -> Unit)?) {
    val app = LocalContext.current.applicationContext
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        holder.base = withContext(Dispatchers.IO) { StatsPrefs.load(app) to ReportData.bounds(app) }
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

    val b = holder.base
    val period = holder.period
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
        holder.data = withContext(Dispatchers.IO) { TrendsLoader.load(app, p, prefs) }
    }

    val state = if (b == null || period == null) null else TrendsState(
        prefs = b.first, firstDate = b.second.firstDate, today = b.second.today, period = period,
        data = holder.data,
    )
    val openDay by rememberUpdatedState(onOpenDay)
    val actions = remember(holder, onOpenDay != null) {
        TrendsActions(
            onKind = { holder.choose(it) },
            onShift = holder::shift,
            onCustomRange = { s, e -> holder.choose(ReportKind.CUSTOM, s, e) },
            onOpenDay = if (onOpenDay == null) null else ({ openDay?.invoke(it) }),
        )
    }
    TrendsScreen(state, actions, modifier, contentPadding)
}

/** The period for a kind and optional dates; without dates, the one containing [today]. */
internal fun periodOf(kind: ReportKind, start: LocalDate?, end: LocalDate?, today: LocalDate, firstDow: DayOfWeek): ReportPeriod =
    if (kind == ReportKind.CUSTOM && start != null && end != null) ReportPeriod(kind, minOf(start, end), maxOf(start, end))
    else ReportPeriod.containing(kind, start ?: today, firstDow)
