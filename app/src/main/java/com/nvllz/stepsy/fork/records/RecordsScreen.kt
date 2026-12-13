@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.records

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.fork.data.RecordStats
import com.nvllz.stepsy.fork.data.Records
import com.nvllz.stepsy.fork.data.Route
import com.nvllz.stepsy.fork.data.Streak
import com.nvllz.stepsy.fork.data.YearToDate
import com.nvllz.stepsy.fork.trends.StatsPrefs
import com.nvllz.stepsy.fork.trends.EmptyCard
import com.nvllz.stepsy.fork.trends.PercentRing
import com.nvllz.stepsy.fork.trends.StatsDates
import com.nvllz.stepsy.fork.trends.StatsFormat
import com.nvllz.stepsy.fork.trends.rememberIs24Hour
import com.nvllz.stepsy.fork.trends.rememberStatsDates

/** The Records screen without its data source: [state] null shows the loading indicator. */
@Composable
fun RecordsScreen(state: RecordsState?, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues()) {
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
        SectionTitle(stringResource(R.string.fork_records_bests))
        Bests(records, dates)
        if (records.goal > 0) {
            SectionTitle(stringResource(R.string.fork_records_streaks))
            Streaks(records, dates)
        }
        if (records.topDays.isNotEmpty()) {
            SectionTitle(stringResource(R.string.fork_records_top_days))
            TopDays(records, dates)
        }
        records.yearToDate?.let { ytd ->
            SectionTitle(stringResource(R.string.fork_records_this_year))
            YearToDateRow(ytd, state.today.year, dates)
        }
        SectionTitle(stringResource(R.string.fork_records_lifetime))
        Lifetime(state, records)
        SectionTitle(stringResource(R.string.fork_records_compare))
        Comparisons(state)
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
        color = cs.tertiaryContainer,
        contentColor = cs.onTertiaryContainer,
    ) {
        Box {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-56).dp).size(210.dp).rotate(-12f)
                    .clip(MaterialShapes.Sunny.toShape()).background(cs.tertiary.copy(alpha = 0.12f)),
            )
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.fork_records_since, dates.user(r.firstDate)), style = MaterialTheme.typography.titleSmall)
                Text(
                    StatsFormat.int(r.totalSteps),
                    style = MaterialTheme.typography.displayLarge,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
                )
                Text(
                    pluralStringResource(R.plurals.steps_word, r.totalSteps.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroChip(StatsFormat.int(r.avgPerDay), stringResource(R.string.fork_trends_per_day), Modifier.weight(1f))
                    HeroChip(distanceText(state, r.totalSteps), stringResource(R.string.fork_trends_distance), Modifier.weight(1f))
                    HeroChip(
                        stringResource(R.string.fork_trends_kcal, StatsFormat.compact(state.prefs.kcal(r.totalSteps))),
                        stringResource(R.string.fork_trends_energy), Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroChip(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

@Composable
private fun Bests(r: Records, dates: StatsDates) {
    val is24 = rememberIs24Hour()
    val day = stringResource(R.string.reports_stat_best_day)
    val week = stringResource(R.string.best_week)
    val month = stringResource(R.string.fork_records_best_month)
    val year = stringResource(R.string.fork_records_best_year)
    val hour = stringResource(R.string.fork_records_best_hour)
    val hourDetail = r.bestHour?.let {
        stringResource(R.string.fork_records_hour_on, "${StatsFormat.hour(it.hour, is24)}–${StatsFormat.hour(it.hour + 1, is24)}", dates.short(it.date))
    }
    Group {
        r.bestDay?.let { b -> item { RecordRow(R.drawable.ic_star, MaterialShapes.Sunny, Tone.PRIMARY, day, dates.withWeekday(b.date), StatsFormat.int(b.steps)) } }
        r.bestWeek?.let { b -> item { RecordRow(R.drawable.ic_firstday, MaterialShapes.Cookie9Sided, Tone.TERTIARY, week, dates.range(b.start, b.end), StatsFormat.int(b.steps)) } }
        r.bestMonth?.let { b -> item { RecordRow(R.drawable.ic_chart_bar, MaterialShapes.Clover4Leaf, Tone.SECONDARY, month, dates.monthYear(b.start), StatsFormat.int(b.steps)) } }
        r.bestYear?.let { b -> item { RecordRow(R.drawable.ic_trophy, MaterialShapes.SoftBurst, Tone.PRIMARY, year, b.start.year.toString(), StatsFormat.int(b.steps)) } }
        r.bestHour?.let { b -> item { RecordRow(R.drawable.ic_clock, MaterialShapes.Pentagon, Tone.TERTIARY, hour, hourDetail, StatsFormat.int(b.steps)) } }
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

@Composable
private fun TopDays(r: Records, dates: StatsDates) {
    val cs = MaterialTheme.colorScheme
    val top = r.topDays.first().steps.coerceAtLeast(1)
    Group {
        r.topDays.forEachIndexed { i, d ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val first = i == 0
                    Box(
                        Modifier.size(40.dp).clip((if (first) MaterialShapes.Sunny else MaterialShapes.Circle).toShape())
                            .background(if (first) cs.primary else cs.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (i + 1).toString(), style = MaterialTheme.typography.titleMedium,
                            color = if (first) cs.onPrimary else cs.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                dates.withWeekday(d.date),
                                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1,
                            )
                            Text(StatsFormat.int(d.steps), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearWavyProgressIndicator(
                            progress = { d.steps.toFloat() / top },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (first) cs.primary else cs.secondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Lifetime(state: RecordsState, r: Records) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(R.drawable.ic_steps, MaterialShapes.Cookie9Sided, Tone.PRIMARY, StatsFormat.int(r.totalSteps), stringResource(R.string.fork_records_total_steps), Modifier.weight(1f))
            Tile(R.drawable.ic_distance, MaterialShapes.Clover4Leaf, Tone.TERTIARY, distanceText(state, r.totalSteps), stringResource(R.string.fork_trends_distance), Modifier.weight(1f))
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(
                R.drawable.ic_calories, MaterialShapes.SoftBurst, Tone.SECONDARY,
                stringResource(R.string.fork_trends_kcal, StatsFormat.int(state.prefs.kcal(r.totalSteps))),
                stringResource(R.string.fork_trends_energy), Modifier.weight(1f),
            )
            Tile(R.drawable.ic_firstday, MaterialShapes.Pentagon, Tone.PRIMARY, StatsFormat.int(r.daysTracked), stringResource(R.string.fork_records_days_tracked), Modifier.weight(1f))
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(R.drawable.ic_chart_line, MaterialShapes.Gem, Tone.TERTIARY, StatsFormat.int(r.avgPerDay), stringResource(R.string.fork_records_avg), Modifier.weight(1f))
            if (r.goal > 0) {
                Surface(Modifier.weight(1f).fillMaxHeight(), shape = MaterialTheme.shapes.large, color = cs.surfaceContainer) {
                    Column(Modifier.padding(16.dp)) {
                        PercentRing(r.goalHitRate)
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.fork_records_goal_rate), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.fork_records_goal_rate_summary, r.goalDays, r.daysTracked, StatsFormat.int(r.goal)),
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(@DrawableRes icon: Int, polygon: RoundedPolygon, tone: Tone, value: String, label: String, modifier: Modifier) {
    val (bg, fg) = toneColors(tone)
    Surface(modifier.fillMaxHeight(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp)) {
            ShapeBadge(icon, polygon = polygon, container = bg, content = fg, size = 40.dp)
            Spacer(Modifier.height(16.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Comparisons(state: RecordsState) {
    val km = state.km
    val cs = MaterialTheme.colorScheme
    val laps = RecordStats.earthLaps(km)
    Group {
        item {
            RecordRow(
                R.drawable.ic_fork_stats_run, MaterialShapes.Cookie7Sided, Tone.SECONDARY,
                stringResource(R.string.fork_records_marathons, StatsFormat.decimal(RecordStats.marathons(km))),
                stringResource(R.string.fork_records_marathons_summary), "",
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (bg, fg) = toneColors(Tone.TERTIARY)
                ShapeBadge(R.drawable.ic_fork_stats_globe, polygon = MaterialShapes.Circle, container = bg, content = fg, size = 44.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (laps < 1) stringResource(R.string.fork_records_earth_share, StatsFormat.percent(laps))
                        else stringResource(R.string.fork_records_earth_laps, StatsFormat.decimal(laps)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.fork_records_earth_summary), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    LinearWavyProgressIndicator(
                        progress = { (laps % 1.0).toFloat().let { if (laps >= 1 && it == 0f) 1f else it } },
                        modifier = Modifier.fillMaxWidth(),
                        color = cs.tertiary,
                    )
                }
            }
        }
        item { JourneyRow(state) }
    }
}

@Composable
private fun YearToDateRow(ytd: YearToDate, year: Int, dates: StatsDates) {
    Group {
        item {
            RecordRow(
                R.drawable.ic_chart_line, MaterialShapes.Gem, Tone.PRIMARY,
                stringResource(R.string.fork_records_ytd, year),
                stringResource(R.string.fork_records_ytd_summary, StatsFormat.int(ytd.lastYear), dates.short(ytd.lastEnd)),
                StatsFormat.int(ytd.thisYear),
            )
        }
        ytd.percent?.let { pct ->
            item {
                RecordRow(
                    if (pct >= 0) R.drawable.ic_fork_home_trending_up else R.drawable.ic_fork_home_trending_down,
                    MaterialShapes.Pentagon, if (pct >= 0) Tone.TERTIARY else Tone.SECONDARY,
                    stringResource(R.string.fork_records_ytd_change, year - 1),
                    null,
                    StatsFormat.signedPercent(pct),
                )
            }
        }
    }
}

/** Lifetime distance measured against [RecordStats.JOURNEYS]: the next route and how far along it. */
@Composable
private fun JourneyRow(state: RecordsState) {
    val cs = MaterialTheme.colorScheme
    val journey = RecordStats.journey(state.km)
    val next = journey.next
    val unit = stringResource(if (state.prefs.imperial) R.string.unit_mi else R.string.unit_km)
    fun dist(km: Double) = StatsFormat.int(Math.round(if (state.prefs.imperial) km * StatsPrefs.MILES_PER_KM else km)) + " " + unit
    Row(verticalAlignment = Alignment.CenterVertically) {
        val (bg, fg) = toneColors(Tone.PRIMARY)
        ShapeBadge(R.drawable.ic_distance, polygon = MaterialShapes.Cookie12Sided, container = bg, content = fg, size = 44.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (next == null) stringResource(R.string.fork_records_journey_all)
                else stringResource(R.string.fork_records_journey_next, routeName(next)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (next == null) stringResource(R.string.fork_records_journey_done, journey.done, RecordStats.JOURNEYS.size)
                else stringResource(R.string.fork_records_journey_progress, dist(state.km), dist(next.km)) + " · " +
                    stringResource(R.string.fork_records_journey_done, journey.done, RecordStats.JOURNEYS.size),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            if (next != null) {
                Spacer(Modifier.height(10.dp))
                LinearWavyProgressIndicator(
                    progress = { (state.km / next.km).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = cs.primary,
                )
            }
        }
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
