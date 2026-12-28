@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.nvllz.stepsy.fork.settings

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.edit
import com.nvllz.stepsy.BuildConfig
import com.nvllz.stepsy.fork.day.DayClock
import com.nvllz.stepsy.fork.day.DayHistory
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.ListRow
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.service.MotionService
import com.nvllz.stepsy.service.isPlayServicesAvailable
import com.nvllz.stepsy.ui.AboutActivity
import com.nvllz.stepsy.ui.BackupActivity
import com.nvllz.stepsy.ui.DailyGoalsActivity
import com.nvllz.stepsy.ui.bodyHeightText
import com.nvllz.stepsy.ui.bodyStepLengthText
import com.nvllz.stepsy.ui.bodyWeightDialogInitial
import com.nvllz.stepsy.ui.bodyWeightText
import com.nvllz.stepsy.ui.bodyWeightToKg
import com.nvllz.stepsy.ui.components.LocalToast
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.ui.components.ToastState
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.BackupScheduler
import com.nvllz.stepsy.util.DebugTools
import com.nvllz.stepsy.util.MockData
import com.nvllz.stepsy.util.MockEffort
import com.nvllz.stepsy.util.MockFocus
import com.nvllz.stepsy.util.Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Everything the settings page shows. Units: cm, kg. */
data class SettingsState(
    val goal: Int = 10_000,
    val imperial: Boolean = false,
    val heightCm: Int = 175,
    val weightKg: Float = 70f,
    val stepLengthCm: Float = 72.6f,
    val vehicleFilterAvailable: Boolean = false,
    val fullBuild: Boolean = false,
    val vehicleFilter: Boolean = false,
    val hourlyBreakdown: Boolean = true,
    /** "Day ends when you sleep"; it only applies with the hourly breakdown on. */
    val dynamicDay: Boolean = true,
    val dayStartHour: Int = 0,
    val dateFormat: String = "yyyy-MM-dd",
    val firstDayOfWeek: Int = 2,
    val language: String = "system",
    val theme: String = "system",
    val is24Hour: Boolean = true,
    val showDebug: Boolean = false,
    val versionName: String = "",
)

internal data class MockRequest(val days: Int, val hourly: Boolean, val effort: MockEffort, val focus: MockFocus)

internal class SettingsActions(
    val setHeight: (cm: Int) -> Unit = {},
    val setStepLength: (cm: Float?) -> Unit = {},
    val setWeight: (kg: Float) -> Unit = {},
    val setVehicleFilter: (Boolean) -> Unit = {},
    val setHourlyBreakdown: (on: Boolean, clearData: Boolean) -> Unit = { _, _ -> },
    val setUnitSystem: (String) -> Unit = {},
    val setDynamicDay: (Boolean) -> Unit = {},
    val setDayStart: (Int) -> Unit = {},
    val setDateFormat: (String) -> Unit = {},
    val setFirstDay: (Int) -> Unit = {},
    val setLanguage: (String) -> Unit = {},
    val setTheme: (String) -> Unit = {},
    val openDailyGoals: () -> Unit = {},
    val openBackup: () -> Unit = {},
    val openAbout: () -> Unit = {},
    val generateMockData: (MockRequest) -> Unit = {},
    val clearData: (steps: Boolean, settings: Boolean, hourly: Boolean) -> Unit = { _, _, _ -> },
)

enum class SettingsSheet {
    Height, StepLength, Weight, UnitSystem, DayStart, DateFormat, FirstDay, Language, HourlyOff, MockData, ClearData,
}

/** The settings page, wired to [AppPreferences]. Hooked from SettingsActivity. */
@Composable
fun ForkSettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current

    val theme by prefsState({ AppPreferences.themeFlow() }, { AppPreferences.theme })
    val height by prefsState({ AppPreferences.heightFlow() }, { AppPreferences.height })
    val weight by prefsState({ AppPreferences.weightFlow() }, { AppPreferences.weight })
    val stepLength by prefsState({ AppPreferences.stepLengthFlow() }, { AppPreferences.stepLength })
    val unitSystem by prefsState({ AppPreferences.unitSystemFlow() }, { AppPreferences.unitSystem })
    val dateFormat by prefsState({ AppPreferences.dateFormatStringFlow() }, { AppPreferences.dateFormatString })
    val firstDay by prefsState({ AppPreferences.firstDayOfWeekFlow() }, { AppPreferences.firstDayOfWeek })
    val dayStart by prefsState({ AppPreferences.dayStartHourFlow() }, { AppPreferences.dayStartHour })
    val vehicle by prefsState({ AppPreferences.vehicleFilterEnabledFlow() }, { AppPreferences.vehicleFilterEnabled })
    val hourly by prefsState({ AppPreferences.hourlyBreakdownFlow() }, { AppPreferences.hourlyBreakdown })
    val goal by prefsState({ AppPreferences.dailyGoalTargetFlow() }, { AppPreferences.dailyGoalTarget })
    var dynamicDay by remember { mutableStateOf(DayClock.dynamicSetting(ctx)) }

    val fullBuild = BuildConfig.HAS_PROPRIETARY_LIBRARIES
    val playServices = remember { fullBuild && isPlayServicesAvailable(ctx) }
    val language = remember {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) "system" else locales[0]?.language ?: "system"
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)

    fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch { AppPreferences.dataStore.edit { block(it) } }
    }

    fun pushHourly(clear: Boolean) {
        ctx.startService(Intent(ctx, MotionService::class.java).apply {
            action = "UPDATE_NOTIFICATION"
            if (clear) putExtra("clear_hourly", true)
        })
    }

    val state = SettingsState(
        goal = goal,
        imperial = unitSystem == Util.UnitSystem.IMPERIAL,
        heightCm = height,
        weightKg = weight,
        stepLengthCm = stepLength,
        vehicleFilterAvailable = playServices,
        fullBuild = fullBuild,
        vehicleFilter = vehicle,
        hourlyBreakdown = hourly,
        dynamicDay = dynamicDay,
        dayStartHour = dayStart,
        dateFormat = dateFormat,
        firstDayOfWeek = firstDay,
        language = language,
        theme = theme,
        is24Hour = is24,
        showDebug = BuildConfig.DEBUG,
        versionName = BuildConfig.VERSION_NAME,
    )

    val actions = SettingsActions(
        setHeight = { cm -> edit { it[AppPreferences.PreferenceKeys.HEIGHT] = cm.toString() } },
        setStepLength = { cm ->
            edit {
                if (cm == null) it.remove(AppPreferences.PreferenceKeys.STEP_LENGTH)
                else it[AppPreferences.PreferenceKeys.STEP_LENGTH] = cm
            }
        },
        setWeight = { kg -> edit { it[AppPreferences.PreferenceKeys.WEIGHT] = kg.toString() } },
        setVehicleFilter = { on -> edit { it[AppPreferences.PreferenceKeys.VEHICLE_FILTER_ENABLED] = on } },
        setHourlyBreakdown = { on, clear ->
            scope.launch {
                AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.HOURLY_BREAKDOWN] = on }
                if (!on && clear) withContext(Dispatchers.IO) { DayHistory.clearWallLog(ctx) }
                pushHourly(!on && clear)
            }
        },
        setUnitSystem = { v -> edit { it[AppPreferences.PreferenceKeys.UNIT_SYSTEM] = v } },
        setDynamicDay = { on ->
            dynamicDay = on
            scope.launch {
                val done = withContext(Dispatchers.IO) { runCatching { DayHistory.switchRule(ctx, on) }.isSuccess }
                dynamicDay = DayClock.dynamicSetting(ctx)
                toast.show(
                    ctx.getString(if (done) R.string.fork_day_resplit_done else R.string.fork_day_resplit_failed),
                    if (done) ToastKind.SUCCESS else ToastKind.ERROR,
                )
            }
        },
        setDayStart = { chosen ->
            scope.launch {
                val nowMs = System.currentTimeMillis()
                val switchAt = withContext(Dispatchers.IO) {
                    AppPreferences.setDayStart(chosen, nowMs).also {
                        Util.refreshDayStartCache()
                        if (chosen != dayStart) BackupScheduler.scheduleBackup(ctx)
                    }
                }
                ctx.startService(Intent(ctx, MotionService::class.java).apply { action = "UPDATE_NOTIFICATION" })
                if (switchAt - nowMs > 60_000L) {
                    val zone = ZoneId.systemDefault()
                    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
                    val trigger = Instant.ofEpochMilli(switchAt).atZone(zone)
                    val at = hourFormatter(is24).format(trigger)
                    val text = if (trigger.toLocalDate() == now.toLocalDate()) {
                        ctx.getString(R.string.day_start_applies_toast, at)
                    } else {
                        ctx.getString(R.string.day_start_applies_toast_tomorrow, at)
                    }
                    toast.show(
                        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
                        ToastKind.INFO,
                        ToastState.DURATION_LONG,
                    )
                }
            }
        },
        setDateFormat = { v -> edit { it[AppPreferences.PreferenceKeys.DATE_FORMAT] = v } },
        setFirstDay = { v -> edit { it[AppPreferences.PreferenceKeys.FIRST_DAY_OF_WEEK] = v.toString() } },
        setLanguage = { v ->
            AppCompatDelegate.setApplicationLocales(
                if (v == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.create(Locale(v)),
            )
        },
        setTheme = { v -> edit { it[AppPreferences.PreferenceKeys.THEME] = v } },
        openDailyGoals = { ctx.startActivity(Intent(ctx, DailyGoalsActivity::class.java)) },
        openBackup = { ctx.startActivity(Intent(ctx, BackupActivity::class.java)) },
        openAbout = { ctx.startActivity(Intent(ctx, AboutActivity::class.java)) },
        generateMockData = { r ->
            scope.launch {
                withContext(Dispatchers.IO) {
                    MockData.generateAndStore(ctx, r.days, r.hourly, r.effort, r.focus)
                    DayHistory.resync(ctx)
                }
            }
        },
        clearData = { steps, settings, hourlyData ->
            scope.launch {
                withContext(Dispatchers.IO) {
                    if (steps) DebugTools.clearAllSteps(ctx)
                    if (steps || hourlyData) DayHistory.clearWallLog(ctx)
                    if (settings) DebugTools.clearSettings(ctx)
                }
                if (hourlyData) pushHourly(true)
            }
        },
    )

    SettingsContent(state, actions, onBack, setupCard = { ForkSetupGaps() })
}

internal fun hourFormatter(is24: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.getDefault())

private fun entries(ctx: Context, entriesRes: Int, valuesRes: Int): List<Pair<String, String>> =
    ctx.resources.getStringArray(valuesRes).zip(ctx.resources.getStringArray(entriesRes)) { v, l -> v to l }

private fun List<Pair<String, String>>.labelOf(value: String) = firstOrNull { it.first == value }?.second ?: value

@Composable
internal fun SettingsContent(
    state: SettingsState,
    actions: SettingsActions,
    onBack: () -> Unit,
    initialSheet: SettingsSheet? = null,
    setupCard: @Composable () -> Unit = {},
) {
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf(initialSheet) }
    val close = { sheet = null }

    val imperial = state.imperial
    val heightUnit = if (imperial) "${stringResource(R.string.unit_ft)}/${stringResource(R.string.unit_in)}" else stringResource(R.string.unit_cm)
    val lengthUnit = stringResource(if (imperial) R.string.unit_in else R.string.unit_cm)
    val weightUnit = stringResource(if (imperial) R.string.unit_lbs else R.string.unit_kg)
    val estimate = Util.estimatedStepLengthCm(state.heightCm)
    val isEstimate = abs(state.stepLengthCm - estimate) < 0.01f
    val stepLengthSummary = (if (isEstimate) "~" else "") + bodyStepLengthText(if (isEstimate) estimate else state.stepLengthCm, imperial, lengthUnit)

    val themes = remember(ctx) { entries(ctx, R.array.theme_entries, R.array.theme_values) }
    val units = remember(ctx) { entries(ctx, R.array.unit_system_entries, R.array.unit_system_values) }
    val dateFormats = remember(ctx) { entries(ctx, R.array.date_format_options, R.array.date_format_values) }
    val weekdays = remember(ctx) { entries(ctx, R.array.weekdays, R.array.weekdays_values).map { (v, l) -> v.toInt() to l } }
    val languages = remember(ctx) { entries(ctx, R.array.language_names, R.array.language_values) }
    val hourFormat = remember(state.is24Hour) { hourFormatter(state.is24Hour) }
    val dayStarts = remember(hourFormat) { Util.DAY_START_PRESETS.map { it to hourFormat.format(LocalTime.of(it, 0)) } }
    val unitValue = if (imperial) "imperial" else "metric"
    val goalSummary = if (state.goal > 0) {
        "${NumberFormat.getIntegerInstance().format(state.goal)} ${ctx.resources.getQuantityString(R.plurals.steps_word, state.goal)}"
    } else {
        stringResource(R.string.daily_goal_none)
    }
    val s: (Int) -> String = ctx::getString

    ForkPage(stringResource(R.string.settings), onBack) {
        setupCard()

        SectionTitle(s(R.string.header_personal_data))
        Group {
            link(s(R.string.pref_height), bodyHeightText(state.heightCm, imperial, heightUnit), R.drawable.ic_height) { sheet = SettingsSheet.Height }
            link(s(R.string.pref_step_length), stepLengthSummary, R.drawable.ic_step_length) { sheet = SettingsSheet.StepLength }
            link(s(R.string.pref_weight), bodyWeightText(state.weightKg, imperial, weightUnit), R.drawable.ic_weight) { sheet = SettingsSheet.Weight }
        }

        SectionTitle(s(R.string.header_general))
        Group {
            link(s(R.string.fork_settings_daily_goal), goalSummary, R.drawable.ic_target, onClick = actions.openDailyGoals)
            toggle(
                s(R.string.pref_vehicle_filter_title),
                s(
                    when {
                        !state.fullBuild -> R.string.pref_vehicle_filter_summary_foss
                        !state.vehicleFilterAvailable -> R.string.vehicle_filter_unavailable
                        else -> R.string.pref_vehicle_filter_summary
                    },
                ),
                R.drawable.ic_car,
                checked = state.vehicleFilterAvailable && state.vehicleFilter,
                enabled = state.vehicleFilterAvailable,
                onCheckedChange = actions.setVehicleFilter,
            )
            toggle(
                s(R.string.hourly_breakdown_title),
                s(R.string.hourly_breakdown_summary),
                R.drawable.ic_clock_breakdown,
                checked = state.hourlyBreakdown,
            ) { on -> if (on) actions.setHourlyBreakdown(true, false) else sheet = SettingsSheet.HourlyOff }
            link(s(R.string.unit_system), units.labelOf(unitValue), R.drawable.ic_unit) { sheet = SettingsSheet.UnitSystem }
            toggle(
                s(R.string.fork_day_dynamic_title),
                s(if (state.hourlyBreakdown) R.string.fork_day_dynamic_summary else R.string.fork_day_dynamic_needs_hourly),
                R.drawable.ic_night,
                checked = state.dynamicDay && state.hourlyBreakdown,
                enabled = state.hourlyBreakdown,
                onCheckedChange = actions.setDynamicDay,
            )
            if (!state.dynamicDay || !state.hourlyBreakdown) {
                link(s(R.string.day_start_title), hourFormat.format(LocalTime.of(state.dayStartHour, 0)), R.drawable.ic_clock) { sheet = SettingsSheet.DayStart }
            }
            link(s(R.string.date_format), state.dateFormat, R.drawable.ic_dateformat) { sheet = SettingsSheet.DateFormat }
            link(
                s(R.string.first_day_of_the_week),
                weekdays.firstOrNull { it.first == state.firstDayOfWeek }?.second ?: state.firstDayOfWeek.toString(),
                R.drawable.ic_firstday,
            ) { sheet = SettingsSheet.FirstDay }
        }

        SectionTitle(s(R.string.header_appearance))
        Group {
            custom { shape ->
                GroupRow(shape) {
                    Column {
                        ListRow(s(R.string.theme), summary = themes.labelOf(state.theme), icon = R.drawable.ic_theme)
                        ConnectedChoice(
                            options = themes.map { (v, l) ->
                                ChoiceOption(
                                    v, l,
                                    when (v) {
                                        "light" -> R.drawable.ic_theme_light
                                        "dark" -> R.drawable.ic_theme_dark
                                        else -> R.drawable.ic_theme
                                    },
                                )
                            },
                            selected = state.theme,
                            onSelect = actions.setTheme,
                            modifier = Modifier.padding(top = 14.dp),
                        )
                    }
                }
            }
            link(s(R.string.app_language), languages.labelOf(state.language), R.drawable.ic_language) { sheet = SettingsSheet.Language }
        }

        SectionTitle(s(R.string.header_data))
        Group {
            link(s(R.string.header_data_backup), s(R.string.pref_backup_summary), R.drawable.ic_backup, onClick = actions.openBackup)
            link(
                s(R.string.fork_settings_about),
                "${s(R.string.about_version)} ${state.versionName} · GPL-3.0",
                R.drawable.ic_info,
                onClick = actions.openAbout,
            )
        }

        if (state.showDebug) {
            SectionTitle(s(R.string.debug_section))
            Group {
                link(s(R.string.mock_data_title), icon = R.drawable.ic_import) { sheet = SettingsSheet.MockData }
                link(s(R.string.clear_data_title), icon = R.drawable.ic_x) { sheet = SettingsSheet.ClearData }
            }
        }
    }

    when (sheet) {
        SettingsSheet.Height -> if (imperial) {
            val (ft, inch) = BodyUnits.feetInches(state.heightCm)
            NumberSheet(
                title = s(R.string.pref_height),
                inputs = listOf(NumberInput(ft.toString(), s(R.string.unit_ft)), NumberInput(inch.toString(), s(R.string.unit_in))),
                isValid = { BodyUnits.imperialHeightValid(it[0], it[1]) },
                onConfirm = { close(); actions.setHeight(BodyUnits.imperialHeightToCm(it[0], it[1])) },
                onDismiss = close,
            )
        } else {
            NumberSheet(
                title = s(R.string.pref_height),
                inputs = listOf(NumberInput(state.heightCm.toString(), heightUnit)),
                isValid = { BodyUnits.metricHeightValid(it[0]) },
                onConfirm = { close(); actions.setHeight(it[0].toInt()) },
                onDismiss = close,
            )
        }
        SettingsSheet.StepLength -> NumberSheet(
            title = s(R.string.pref_step_length),
            description = s(R.string.fork_settings_step_length_hint),
            inputs = listOf(NumberInput(BodyUnits.stepLengthInitial(state.stepLengthCm, imperial), lengthUnit, allowDecimal = true)),
            isValid = { BodyUnits.stepLengthValid(it[0], imperial) },
            onConfirm = { close(); actions.setStepLength(BodyUnits.stepLengthToCm(it[0], imperial)) },
            onDismiss = close,
        )
        SettingsSheet.Weight -> NumberSheet(
            title = s(R.string.pref_weight),
            inputs = listOf(NumberInput(bodyWeightDialogInitial(state.weightKg, imperial), weightUnit)),
            isValid = { BodyUnits.weightValid(it[0], imperial) },
            onConfirm = { close(); actions.setWeight(bodyWeightToKg(it[0], imperial)) },
            onDismiss = close,
        )
        SettingsSheet.UnitSystem -> ChoiceSheet(s(R.string.unit_system), units, unitValue, { close(); actions.setUnitSystem(it) }, close)
        SettingsSheet.DayStart -> ChoiceSheet(
            s(R.string.day_start_title), dayStarts, state.dayStartHour,
            { close(); actions.setDayStart(it) }, close,
            description = s(R.string.day_start_description),
        )
        SettingsSheet.DateFormat -> ChoiceSheet(s(R.string.date_format), dateFormats, state.dateFormat, { close(); actions.setDateFormat(it) }, close)
        SettingsSheet.FirstDay -> ChoiceSheet(s(R.string.first_day_of_the_week), weekdays, state.firstDayOfWeek, { close(); actions.setFirstDay(it) }, close)
        SettingsSheet.Language -> ChoiceSheet(s(R.string.app_language), languages, state.language, { close(); actions.setLanguage(it) }, close)
        SettingsSheet.HourlyOff -> HourlyOffDialog(
            onConfirm = { clear -> close(); actions.setHourlyBreakdown(false, clear) },
            onDismiss = close,
        )
        SettingsSheet.MockData -> MockDataSheet(onGenerate = { close(); actions.generateMockData(it) }, onDismiss = close)
        SettingsSheet.ClearData -> ClearDataDialog(
            onApply = { a, b, c -> close(); actions.clearData(a, b, c) },
            onDismiss = close,
        )
        null -> Unit
    }
}

@Composable
private fun HourlyOffDialog(onConfirm: (clearData: Boolean) -> Unit, onDismiss: () -> Unit) {
    var clear by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ShapeBadge(
                R.drawable.ic_clock_breakdown,
                polygon = MaterialShapes.Cookie6Sided,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                size = 56.dp,
            )
        },
        title = { Text(stringResource(R.string.hourly_off_confirm_title)) },
        text = {
            Column {
                Text(stringResource(R.string.hourly_off_confirm_message))
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.medium)
                        .toggleable(clear, role = Role.Checkbox) { clear = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = clear, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Text(stringResource(R.string.hourly_off_confirm_clear_data), style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(clear) }) { Text(stringResource(R.string.hourly_off_confirm_action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun MockDataSheet(onGenerate: (MockRequest) -> Unit, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        MockDataContent(onGenerate, onDismiss)
    }
}

@Composable
internal fun MockDataContent(onGenerate: (MockRequest) -> Unit, onCancel: () -> Unit) {
    var days by remember { mutableStateOf(1096) }
    var hourly by remember { mutableStateOf(true) }
    var effort by remember { mutableStateOf(MockEffort.AVERAGE) }
    var focus by remember { mutableStateOf(MockFocus.BALANCED) }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        SheetHeader(stringResource(R.string.mock_data_title), stringResource(R.string.mock_data_message))
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectedChoice(
                listOf(
                    ChoiceOption(180, stringResource(R.string.mock_data_6_mo)),
                    ChoiceOption(365, stringResource(R.string.mock_data_1_y)),
                    ChoiceOption(1096, stringResource(R.string.mock_data_3_y)),
                ),
                days, { days = it },
            )
            ConnectedChoice(
                listOf(
                    ChoiceOption(true, stringResource(R.string.mock_data_with_hourly)),
                    ChoiceOption(false, stringResource(R.string.mock_data_without_hourly)),
                ),
                hourly, { hourly = it },
            )
            ConnectedChoice(
                listOf(
                    ChoiceOption(MockEffort.BEGINNER, stringResource(R.string.mock_data_effort_beginner)),
                    ChoiceOption(MockEffort.AVERAGE, stringResource(R.string.mock_data_effort_average)),
                    ChoiceOption(MockEffort.HEAVY, stringResource(R.string.mock_data_effort_heavy)),
                ),
                effort, { effort = it },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    MockFocus.BALANCED to R.string.mock_data_focus_balanced,
                    MockFocus.NIGHT to R.string.mock_data_focus_night,
                    MockFocus.MORNING to R.string.mock_data_focus_morning,
                    MockFocus.AFTERNOON to R.string.mock_data_focus_afternoon,
                    MockFocus.EVENING to R.string.mock_data_focus_evening,
                ).forEach { (value, label) ->
                    ToggleButton(checked = focus == value, onCheckedChange = { focus = value }) { Text(stringResource(label)) }
                }
            }
        }
        SheetButtons(
            confirm = stringResource(R.string.mock_data_generate),
            onConfirm = { onGenerate(MockRequest(days, hourly, effort, focus)) },
            onCancel = onCancel,
        )
    }
}

@Composable
private fun ClearDataDialog(onApply: (steps: Boolean, settings: Boolean, hourly: Boolean) -> Unit, onDismiss: () -> Unit) {
    var steps by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var hourly by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_data_title)) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(steps, { steps = !steps }, { Text(stringResource(R.string.clear_chip_steps)) })
                FilterChip(settings, { settings = !settings }, { Text(stringResource(R.string.settings)) })
                FilterChip(hourly, { hourly = !hourly }, { Text(stringResource(R.string.clear_chip_hourly)) })
            }
        },
        confirmButton = { TextButton(onClick = { onApply(steps, settings, hourly) }) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
