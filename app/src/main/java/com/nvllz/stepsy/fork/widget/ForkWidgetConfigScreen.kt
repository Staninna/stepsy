@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.widget

import android.content.Context
import android.os.Build
import android.widget.FrameLayout
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.ListRow
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.settings.toggle
import com.nvllz.stepsy.fork.theme.LocalForkDark
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import com.nvllz.stepsy.ui.widgetconfig.WidgetReachedColor
import com.nvllz.stepsy.ui.widgetconfig.WidgetStepCountFormat
import com.nvllz.stepsy.ui.widgetconfig.WidgetThemeMode
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlin.random.Random

private const val SAMPLE_STEPS = 12345

/**
 * The fork's widget configuration screen: a live preview of the widget on a wallpaper-like card,
 * then the options in grouped cards. Same parameters as upstream's WidgetConfigScreen, so the
 * configure activity hands off with one changed line. [sample] supplies the preview's numbers.
 */
@Composable
fun ForkWidgetConfigScreen(
    type: WidgetConfigType,
    appWidgetId: Int,
    initial: WidgetConfigValues,
    onSave: (WidgetConfigValues) -> Unit,
    modifier: Modifier = Modifier,
    sample: (Context, Int) -> ForkWidgetContent = { context, steps -> ForkWidgetContent.current(context, steps, type) },
) {
    val context = LocalContext.current
    val start = remember(appWidgetId) { ForkWidgetPrefs.withForkDefaults(context, appWidgetId, initial) }

    var opacity by rememberSaveable(appWidgetId) { mutableFloatStateOf(start.opacity.toFloat()) }
    var textScale by rememberSaveable(appWidgetId) { mutableFloatStateOf(start.textScale.toFloat()) }
    var dynamicColors by rememberSaveable(appWidgetId) { mutableStateOf(start.useDynamicColors) }
    var themeMode by rememberSaveable(appWidgetId) { mutableStateOf(start.themeMode) }
    var format by rememberSaveable(appWidgetId) { mutableStateOf(start.stepCountFormat) }
    var showSteps by rememberSaveable(appWidgetId) { mutableStateOf(start.showSteps) }
    var showDistance by rememberSaveable(appWidgetId) { mutableStateOf(start.showDistance) }
    var showPercent by rememberSaveable(appWidgetId) { mutableStateOf(start.showPercent) }
    var reachedColor by rememberSaveable(appWidgetId) { mutableStateOf(start.reachedColor) }
    var inverseBackdrop by rememberSaveable(appWidgetId) { mutableStateOf(false) }
    var previewSteps by rememberSaveable(appWidgetId) { mutableIntStateOf(SAMPLE_STEPS) }

    val values = WidgetConfigValues(
        opacity = opacity.roundToInt(),
        useDynamicColors = dynamicColors,
        textScale = textScale.roundToInt(),
        themeMode = themeMode,
        stepCountFormat = format,
        showSteps = showSteps,
        showDistance = showDistance,
        showPercent = showPercent,
        reachedColor = reachedColor,
    )
    val content = remember(previewSteps) { sample(context, previewSteps) }
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 0 } }
    val activity = LocalActivity.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(type.titleRes())) },
                navigationIcon = {
                    IconButton(onClick = { activity?.finish() }) {
                        Icon(painterResource(R.drawable.ic_x), contentDescription = stringResource(R.string.fork_widget_cancel))
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Button(
                    onClick = { onSave(values) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(56.dp),
                    contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.widget_pref_btn_save), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            PreviewCard(
                type = type,
                values = values,
                content = content,
                inverse = inverseBackdrop,
                onInvert = { inverseBackdrop = !inverseBackdrop },
                onShuffle = { previewSteps = Random.nextInt(100, 16_001) },
            )
            if (type == WidgetConfigType.RING) Text(
                stringResource(R.string.fork_widget_wide_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )

            SectionTitle(stringResource(R.string.fork_widget_section_look))
            val colorsTitle = stringResource(R.string.fork_widget_dynamic_colors)
            val colorsSummary = stringResource(R.string.fork_widget_dynamic_colors_summary)
            Group {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    toggle(colorsTitle, colorsSummary, R.drawable.ic_bulb, checked = dynamicColors) { dynamicColors = it }
                }
                item {
                    ListRow(title = stringResource(R.string.theme), icon = R.drawable.ic_theme)
                    Spacer(Modifier.height(12.dp))
                    Connected(
                        options = WidgetThemeMode.entries,
                        isChecked = { it == themeMode },
                        onClick = { themeMode = it },
                        icon = { it.iconRes() },
                        label = { stringResource(it.labelRes()) },
                    )
                }
                item {
                    SliderRow(
                        title = stringResource(R.string.fork_widget_bg_opacity),
                        value = opacity,
                        onValueChange = { opacity = it },
                        range = 0f..100f,
                        steps = 0,
                        valueLabel = percent.format(opacity.roundToInt() / 100.0),
                    )
                }
            }

            SectionTitle(stringResource(R.string.fork_widget_section_content))
            Group {
                item {
                    ListRow(
                        title = stringResource(R.string.widget_pref_step_count_format),
                        summary = stringResource(format.labelRes()),
                        icon = R.drawable.ic_steps,
                    )
                    Spacer(Modifier.height(12.dp))
                    Connected(
                        options = WidgetStepCountFormat.entries,
                        isChecked = { it == format },
                        onClick = { format = it },
                        label = { it.format(context, SAMPLE_STEPS) },
                    )
                }
                if (type != WidgetConfigType.PLAIN) {
                    item {
                        ListRow(title = stringResource(R.string.widget_pref_content_title), icon = R.drawable.ic_content)
                        Spacer(Modifier.height(12.dp))
                        val ring = type == WidgetConfigType.RING
                        val secondary = if (ring) showPercent else showDistance
                        Connected(
                            options = listOf(true, false),
                            isChecked = { primary -> if (primary) showSteps else secondary },
                            onClick = { primary ->
                                when {
                                    primary -> showSteps = !showSteps
                                    ring -> showPercent = !showPercent
                                    else -> showDistance = !showDistance
                                }
                            },
                            multiSelect = true,
                            label = { primary ->
                                stringResource(
                                    when {
                                        primary -> R.string.widget_pref_content_steps
                                        ring -> R.string.widget_pref_content_percent
                                        else -> R.string.widget_pref_content_distance
                                    },
                                )
                            },
                        )
                    }
                }
                item {
                    SliderRow(
                        title = stringResource(R.string.fork_widget_text_scale),
                        value = textScale,
                        onValueChange = { textScale = it },
                        range = type.textScaleFrom..type.textScaleTo,
                        steps = ((type.textScaleTo - type.textScaleFrom) / WidgetConfigType.TEXT_SCALE_STEP - 1).roundToInt().coerceAtLeast(0),
                        valueLabel = percent.format(textScale.roundToInt() / 100.0),
                    )
                }
            }

            if (type == WidgetConfigType.RING) {
                SectionTitle(stringResource(R.string.fork_widget_section_goal))
                Group {
                    item {
                        ListRow(
                            title = stringResource(R.string.widget_pref_ring_reached_color),
                            summary = stringResource(R.string.fork_widget_reached_summary),
                            icon = R.drawable.ic_target,
                        )
                        Spacer(Modifier.height(12.dp))
                        Swatches(values = values, selected = reachedColor, onSelect = { reachedColor = it })
                    }
                }
            }
        }
    }
}

/** The widget as the launcher would draw it, on a card that stands in for the wallpaper. */
@Composable
private fun PreviewCard(
    type: WidgetConfigType,
    values: WidgetConfigValues,
    content: ForkWidgetContent,
    inverse: Boolean,
    onInvert: () -> Unit,
    onShuffle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalForkDark.current
    val context = LocalContext.current
    val widgetContext = remember(context, dark) { ForkWidgetColors.configured(context, dark) }
    val size = ForkWidgetSize.of(type)
    val backdrop = if (inverse) {
        Brush.linearGradient(listOf(scheme.inverseSurface, scheme.inversePrimary))
    } else {
        Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer))
    }
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(if (type == WidgetConfigType.RING) 236.dp else 176.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(backdrop),
    ) {
        AndroidView(
            modifier = Modifier
                .align(Alignment.Center)
                .size(size.width.dp, size.height.dp)
                .clearAndSetSemantics {},
            factory = { FrameLayout(widgetContext) },
            update = { host ->
                val views = ForkWidgets.build(widgetContext, type, content, values, size)
                host.removeAllViews()
                host.addView(views.apply(widgetContext, host))
            },
        )
        Column(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(onClick = onInvert) {
                Icon(
                    painterResource(if (inverse == dark) R.drawable.ic_theme_dark else R.drawable.ic_theme_light),
                    contentDescription = stringResource(R.string.widget_pref_invert_bg),
                    modifier = Modifier.size(20.dp),
                )
            }
            FilledTonalIconButton(onClick = onShuffle) {
                Icon(
                    painterResource(R.drawable.ic_shuffle),
                    contentDescription = stringResource(R.string.widget_pref_shuffle_preview),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** A connected button group: single choice by default, independent toggles with [multiSelect]. */
@Composable
private fun <T> Connected(
    options: List<T>,
    isChecked: (T) -> Boolean,
    onClick: (T) -> Unit,
    label: @Composable (T) -> String,
    icon: ((T) -> Int)? = null,
    multiSelect: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().then(if (multiSelect) Modifier else Modifier.selectableGroup()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val checked = isChecked(option)
            ToggleButton(
                checked = checked,
                onCheckedChange = { onClick(option) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = if (multiSelect) Role.Checkbox else Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            ) {
                val iconRes = when {
                    multiSelect && checked -> R.drawable.ic_check
                    else -> icon?.invoke(option)
                }
                if (iconRes != null) {
                    Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                }
                Text(label(option), maxLines = 1)
            }
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            valueLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Slider(value = value, onValueChange = onValueChange, valueRange = range, steps = steps)
}

/** Reached-color picker. The chosen swatch turns into a cookie, the others stay round. */
@Composable
private fun Swatches(values: WidgetConfigValues, selected: WidgetReachedColor, onSelect: (WidgetReachedColor) -> Unit) {
    val context = LocalContext.current
    val dark = LocalForkDark.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        WidgetReachedColor.entries.forEach { option ->
            val tone = remember(option, values.themeMode, values.useDynamicColors, dark) {
                ForkWidgets.reachedTone(context, values, option)
            }
            val color = Color(if (dark) tone.night else tone.day)
            val active = option == selected
            val name = stringResource(option.labelRes())
            Box(
                Modifier
                    .size(48.dp)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(option) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                val shape = if (active) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape()
                Box(
                    Modifier
                        .size(if (active) 46.dp else 36.dp)
                        .clip(shape)
                        .background(color),
                    contentAlignment = Alignment.Center,
                ) {
                    if (active) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = if (color.luminance() > 0.4f) Color.Black else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun WidgetConfigType.titleRes() = when (this) {
    WidgetConfigType.ICON -> R.string.fork_widget_title_icon
    WidgetConfigType.COMPACT -> R.string.fork_widget_title_compact
    WidgetConfigType.PLAIN -> R.string.fork_widget_title_plain
    WidgetConfigType.RING -> R.string.fork_widget_title_ring
}

@DrawableRes
private fun WidgetThemeMode.iconRes() = when (this) {
    WidgetThemeMode.SYSTEM -> R.drawable.ic_theme
    WidgetThemeMode.LIGHT -> R.drawable.ic_theme_light
    WidgetThemeMode.DARK -> R.drawable.ic_theme_dark
}

private fun WidgetThemeMode.labelRes() = when (this) {
    WidgetThemeMode.SYSTEM -> R.string.preference_system
    WidgetThemeMode.LIGHT -> R.string.theme_light
    WidgetThemeMode.DARK -> R.string.theme_dark
}

private fun WidgetStepCountFormat.labelRes() = when (this) {
    WidgetStepCountFormat.PLAIN -> R.string.widget_step_count_format_plain
    WidgetStepCountFormat.DELIMITED -> R.string.widget_step_count_format_delimited
    WidgetStepCountFormat.SHORT -> R.string.widget_step_count_format_short
}

private fun WidgetReachedColor.labelRes() = when (this) {
    WidgetReachedColor.DEFAULT -> R.string.fork_widget_color_default
    WidgetReachedColor.GREEN -> R.string.fork_widget_color_green
    WidgetReachedColor.RED -> R.string.fork_widget_color_red
    WidgetReachedColor.BLUE -> R.string.fork_widget_color_blue
    WidgetReachedColor.ORANGE -> R.string.fork_widget_color_orange
    WidgetReachedColor.PINK -> R.string.fork_widget_color_pink
}
