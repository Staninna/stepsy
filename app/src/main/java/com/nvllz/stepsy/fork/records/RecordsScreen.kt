@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.records

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.HeroStats
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.data.DayBest
import com.nvllz.stepsy.fork.data.RecordStats
import com.nvllz.stepsy.fork.data.Records
import com.nvllz.stepsy.fork.data.Route
import com.nvllz.stepsy.fork.data.Streak
import com.nvllz.stepsy.fork.data.YearToDate
import com.nvllz.stepsy.fork.trends.EmptyCard
import com.nvllz.stepsy.fork.trends.StatsDates
import com.nvllz.stepsy.fork.trends.StatsFormat
import com.nvllz.stepsy.fork.trends.StatsPrefs
import com.nvllz.stepsy.fork.trends.rememberIs24Hour
import com.nvllz.stepsy.fork.trends.rememberStatsDates
import com.nvllz.stepsy.util.ReportKind
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

/**
 * The Records screen without its data source: [state] null shows the loading indicator. A record
 * opens its day or its period when [onOpenDay] and [onOpenPeriod] are there.
 */
@Composable
fun RecordsScreen(
    state: RecordsState?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onOpenDay: ((LocalDate) -> Unit)? = null,
    onOpenPeriod: ((ReportKind, LocalDate) -> Unit)? = null,
) {
    val records = state?.records
    if (state == null || records == null) {
        Box(modifier.fillMaxSize().padding(contentPadding).padding(16.dp), contentAlignment = Alignment.Center) {
            if (state == null) LoadingIndicator(Modifier.size(64.dp))
            else EmptyCard(stringResource(R.string.fork_records_empty), R.drawable.ic_trophy)
        }
        return
    }
    val dates = rememberStatsDates(state.prefs.datePattern, state.today)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(top = 8.dp, bottom = 24.dp),
    ) {
        Hero(state, records, dates)
        Spacer(Modifier.height(16.dp))
        JourneyCard(state)
        if (records.topDays.isNotEmpty()) {
            SectionTitle(stringResource(R.string.fork_records_top_days))
            Podium(records.topDays, dates, onOpenDay)
        }
        if (records.bestWeek != null) {
            SectionTitle(stringResource(R.string.fork_records_bests))
            Bests(records, dates, onOpenDay, onOpenPeriod)
        }
        if (records.goal > 0) {
            SectionTitle(stringResource(R.string.fork_records_streaks))
            Streaks(records, dates)
        }
        records.yearToDate?.let { ytd ->
            SectionTitle(stringResource(R.string.fork_records_this_year))
            YearToDateRow(ytd, state.today.year, dates)
        }
    }
}

@Composable
private fun distanceText(state: RecordsState, steps: Long): String =
    StatsFormat.decimal(state.prefs.distance(steps)) + " " + stringResource(if (state.prefs.imperial) R.string.unit_mi else R.string.unit_km)

@Composable
private fun Hero(state: RecordsState, r: Records, dates: StatsDates) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.primaryContainer,
        contentColor = cs.onPrimaryContainer,
    ) {
        Box {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-56).dp).size(210.dp).rotate(-12f)
                    .clip(MaterialShapes.Sunny.toShape()).background(cs.primary.copy(alpha = 0.10f)),
            )
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.fork_records_since, dates.user(r.firstDate)), style = MaterialTheme.typography.titleSmall)
                Text(
                    StatsFormat.int(r.totalSteps),
                    style = MaterialTheme.typography.displayLargeEmphasized,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
                )
                Text(
                    pluralStringResource(R.plurals.steps_word, r.totalSteps.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(20.dp))
                HeroStats(
                    listOfNotNull(
                        StatsFormat.int(r.avgPerDay) to stringResource(R.string.fork_trends_per_day),
                        distanceText(state, r.totalSteps) to stringResource(R.string.fork_trends_distance),
                        stringResource(R.string.fork_trends_kcal, StatsFormat.compact(state.prefs.kcal(r.totalSteps))) to stringResource(R.string.fork_trends_energy),
                        StatsFormat.int(r.daysTracked) to stringResource(R.string.fork_records_days_tracked),
                        if (r.goal > 0) StatsFormat.percent(r.goalHitRate / 100.0) to stringResource(R.string.fork_records_goal_rate) else null,
                    ),
                )
            }
        }
    }
}

private enum class Tone { PRIMARY, SECONDARY, TERTIARY }

@Composable
private fun toneColors(t: Tone): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (t) {
        Tone.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        Tone.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
        Tone.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
    }
}

/** A Group row with a shaped badge, a title, a detail line and the value at the end. */
@Composable
private fun RecordRow(@DrawableRes icon: Int, polygon: RoundedPolygon, tone: Tone, title: String, detail: String?, value: String) {
    val (bg, fg) = toneColors(tone)
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShapeBadge(icon, polygon = polygon, container = bg, content = fg, size = 44.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

@Composable
private fun Bests(r: Records, dates: StatsDates, onOpenDay: ((LocalDate) -> Unit)?, onOpenPeriod: ((ReportKind, LocalDate) -> Unit)?) {
    val is24 = rememberIs24Hour()
    val week = stringResource(R.string.best_week)
    val month = stringResource(R.string.fork_records_best_month)
    val year = stringResource(R.string.fork_records_best_year)
    val hour = stringResource(R.string.fork_records_best_hour)
    val hourDetail = r.bestHour?.let {
        stringResource(R.string.fork_records_hour_on, "${StatsFormat.hour(it.hour, is24)}–${StatsFormat.hour(it.hour + 1, is24)}", dates.short(it.date))
    }
    val openDay = stringResource(R.string.fork_trends_open_day)
    val openPeriod = stringResource(R.string.fork_records_open_trends)
    fun toPeriod(kind: ReportKind, start: LocalDate): (() -> Unit)? = onOpenPeriod?.let { { it(kind, start) } }
    Group {
        r.bestWeek?.let { b ->
            item(toPeriod(ReportKind.WEEK, b.start), openPeriod) {
                RecordRow(R.drawable.ic_firstday, MaterialShapes.Cookie9Sided, Tone.TERTIARY, week, dates.range(b.start, b.end), StatsFormat.int(b.steps))
            }
        }
        r.bestMonth?.let { b ->
            item(toPeriod(ReportKind.MONTH, b.start), openPeriod) {
                RecordRow(R.drawable.ic_chart_bar, MaterialShapes.Clover4Leaf, Tone.SECONDARY, month, dates.monthYear(b.start), StatsFormat.int(b.steps))
            }
        }
        r.bestYear?.let { b ->
            item(toPeriod(ReportKind.YEAR, b.start), openPeriod) {
                RecordRow(R.drawable.ic_trophy, MaterialShapes.SoftBurst, Tone.PRIMARY, year, b.start.year.toString(), StatsFormat.int(b.steps))
            }
        }
        r.bestHour?.let { b ->
            item(onOpenDay?.let { { it(b.date) } }, openDay) {
                RecordRow(R.drawable.ic_clock, MaterialShapes.Pentagon, Tone.TERTIARY, hour, hourDetail, StatsFormat.int(b.steps))
            }
        }
    }
}

@Composable
private fun Streaks(r: Records, dates: StatsDates) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StreakCard(
            stringResource(R.string.fork_records_streak_current), r.currentStreak,
            detail = r.currentStreak?.let { stringResource(R.string.fork_records_streak_since, dates.short(it.start)) }
                ?: stringResource(R.string.fork_records_streak_none, StatsFormat.int(r.goal)),
            polygon = MaterialShapes.Cookie12Sided, primary = true, modifier = Modifier.weight(1f),
        )
        StreakCard(
            stringResource(R.string.fork_records_streak_longest), r.longestStreak,
            detail = r.longestStreak?.let { dates.range(it.start, it.end) } ?: stringResource(R.string.fork_records_streak_none, StatsFormat.int(r.goal)),
            polygon = MaterialShapes.Clover8Leaf, primary = false, modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StreakCard(title: String, streak: Streak?, detail: String, polygon: RoundedPolygon, primary: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val days = streak?.days ?: 0
    Surface(modifier.fillMaxHeight(), shape = MaterialTheme.shapes.extraLarge, color = if (primary) cs.primaryContainer else cs.surfaceContainer) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (primary) cs.onPrimaryContainer else cs.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.size(84.dp).clip(polygon.toShape()).background(if (primary) cs.primary else cs.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    StatsFormat.int(days), style = MaterialTheme.typography.headlineLarge, maxLines = 1,
                    color = if (primary) cs.onPrimary else cs.onSecondaryContainer,
                    autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 32.sp),
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                pluralStringResource(R.plurals.days_word_only, days),
                style = MaterialTheme.typography.titleMedium,
                color = if (primary) cs.onPrimaryContainer else cs.onSurface,
            )
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = if (primary) cs.onPrimaryContainer else cs.onSurfaceVariant)
        }
    }
}

/** The three best days, second, first, third, the first as the largest shape. */
@Composable
private fun Podium(days: List<DayBest>, dates: StatsDates, onOpenDay: ((LocalDate) -> Unit)?) {
    val open = stringResource(R.string.fork_trends_open_day)
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            for (rank in listOf(1, 0, 2)) {
                val day = days.getOrNull(rank) ?: continue
                val words = stringResource(R.string.fork_home_day_description, dates.withWeekday(day.date), StatsFormat.int(day.steps))
                Column(
                    Modifier.weight(if (rank == 0) 1.35f else 1f).clip(MaterialTheme.shapes.large)
                        .then(
                            if (onOpenDay == null) Modifier
                            else Modifier.clickable(onClickLabel = open, role = Role.Button) { onOpenDay(day.date) },
                        )
                        .clearAndSetSemantics { contentDescription = "${rank + 1}, $words" }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PodiumShape(rank, day.steps)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        dates.withWeekday(day.date), textAlign = TextAlign.Center, maxLines = 2,
                        style = if (rank == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        color = if (rank == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumShape(rank: Int, steps: Int) {
    val cs = MaterialTheme.colorScheme
    val first = rank == 0
    val (container, content) = when (rank) {
        0 -> cs.primary to cs.onPrimary
        1 -> cs.tertiaryContainer to cs.onTertiaryContainer
        else -> cs.secondaryContainer to cs.onSecondaryContainer
    }
    Column(
        Modifier.fillMaxWidth().widthIn(max = if (first) 152.dp else 104.dp).aspectRatio(1f)
            .clip((if (first) MaterialShapes.Sunny else MaterialShapes.Cookie9Sided).toShape()).background(container),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text((rank + 1).toString(), style = MaterialTheme.typography.labelLarge, color = content)
        Text(
            StatsFormat.int(steps), color = content, maxLines = 1,
            style = if (first) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.titleMedium,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = if (first) 24.sp else 16.sp),
            modifier = Modifier.padding(horizontal = if (first) 22.dp else 14.dp),
        )
    }
}

@Composable
private fun YearToDateRow(ytd: YearToDate, year: Int, dates: StatsDates) {
    val pct = ytd.percent
    Group {
        item {
            RecordRow(
                when {
                    pct == null -> R.drawable.ic_chart_line
                    pct >= 0 -> R.drawable.ic_fork_home_trending_up
                    else -> R.drawable.ic_fork_home_trending_down
                },
                MaterialShapes.Gem, if (pct != null && pct < 0) Tone.SECONDARY else Tone.PRIMARY,
                stringResource(R.string.fork_records_ytd, year),
                pct?.let {
                    stringResource(R.string.fork_records_ytd_change, StatsFormat.signedPercent(it), StatsFormat.int(ytd.lastYear), dates.short(ytd.lastEnd))
                },
                StatsFormat.int(ytd.thisYear),
            )
        }
    }
}

/**
 * Lifetime distance along the way to the next route of [RecordStats.JOURNEYS]: you are the shape on
 * the path, the routes behind you are the dots, the next one is the finish.
 */
@Composable
private fun JourneyCard(state: RecordsState) {
    val cs = MaterialTheme.colorScheme
    val journey = RecordStats.journey(state.km)
    val next = journey.next
    val unit = stringResource(if (state.prefs.imperial) R.string.unit_mi else R.string.unit_km)
    fun dist(km: Double) = StatsFormat.int(Math.round(if (state.prefs.imperial) km * StatsPrefs.MILES_PER_KM else km)) + " " + unit
    val laps = RecordStats.earthLaps(state.km)
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer) {
        Column(Modifier.padding(20.dp)) {
            Text(
                if (next == null) stringResource(R.string.fork_records_journey_all)
                else stringResource(R.string.fork_records_journey_next, routeName(next)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                listOfNotNull(
                    next?.let { stringResource(R.string.fork_records_journey_progress, dist(state.km), dist(it.km)) },
                    stringResource(R.string.fork_records_journey_done, journey.done, RecordStats.JOURNEYS.size),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            JourneyPath(
                progress = if (next == null) 1f else (state.km / next.km).toFloat().coerceIn(0f, 1f),
                passed = if (next == null) emptyList() else RecordStats.JOURNEYS.take(journey.done).map { (it.km / next.km).toFloat() },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.fork_records_marathons, StatsFormat.decimal(RecordStats.marathons(state.km))) + " · " +
                    if (laps < 1) stringResource(R.string.fork_records_earth_share, StatsFormat.percent(laps))
                    else stringResource(R.string.fork_records_earth_laps, StatsFormat.decimal(laps)),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
    }
}

/** A winding path from start to finish, walked up to [progress], with a dot at each share in [passed]. */
@Composable
private fun JourneyPath(progress: Float, passed: List<Float>) {
    val cs = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val marker = 44.dp
    val finish = 36.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(112.dp)) {
        val density = LocalDensity.current
        val (w, h) = with(density) { maxWidth.toPx() to maxHeight.toPx() }
        val edge = with(density) { (marker / 2).toPx() }
        val measure = remember(w, h, rtl) {
            val path = Path()
            val points = 96
            for (i in 0..points) {
                val t = i / points.toFloat()
                val x = edge + (w - 2 * edge) * t
                val y = h / 2 + sin(t * 2.5 * 2 * PI).toFloat() * (h / 2 - edge)
                val at = if (rtl) w - x else x
                if (i == 0) path.moveTo(at, y) else path.lineTo(at, y)
            }
            PathMeasure().apply { setPath(path, false) }
        }
        val walked = remember(measure, progress) { Path().also { measure.getSegment(0f, measure.length * progress, it, true) } }
        val whole = remember(measure) { Path().also { measure.getSegment(0f, measure.length, it, true) } }
        Canvas(Modifier.matchParentSize()) {
            drawPath(whole, cs.surfaceContainerHighest, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(walked, cs.primary, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            for (share in passed) drawCircle(cs.onPrimary, 3.dp.toPx(), measure.getPosition(measure.length * share))
        }
        fun Modifier.at(share: Float, size: Dp) = with(density) {
            val p = measure.getPosition(measure.length * share)
            absoluteOffset((p.x - size.toPx() / 2).toDp(), (p.y - size.toPx() / 2).toDp())
        }
        val box = Modifier.align(AbsoluteAlignment.TopLeft)
        ShapeBadge(R.drawable.ic_trophy, box.at(1f, finish), MaterialShapes.Sunny, cs.tertiaryContainer, cs.onTertiaryContainer, finish)
        ShapeBadge(R.drawable.ic_fork_stats_run, box.at(progress, marker), MaterialShapes.Cookie9Sided, cs.primary, cs.onPrimary, marker)
    }
}

@Composable
private fun routeName(route: Route): String = stringResource(
    when (route.key) {
        "west_highland_way" -> R.string.fork_route_west_highland_way
        "camino_frances" -> R.string.fork_route_camino_frances
        "te_araroa" -> R.string.fork_route_te_araroa
        "appalachian_trail" -> R.string.fork_route_appalachian_trail
        "pacific_crest_trail" -> R.string.fork_route_pacific_crest_trail
        "earth" -> R.string.fork_route_earth
        else -> R.string.fork_route_moon
    },
)
