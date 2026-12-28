@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.settings

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.GroupScope
import com.nvllz.stepsy.fork.common.ListRow
import com.nvllz.stepsy.fork.common.pressedGroupShape
import com.nvllz.stepsy.fork.common.withToggleHaptic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * A settings-style page: a large flexible app bar that collapses as the content scrolls, and a
 * scrolling column under it that runs edge to edge behind the navigation bar.
 */
@Composable
fun ForkPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 24.dp),
            content = content,
        )
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(
            painterResource(R.drawable.ic_fork_settings_back),
            contentDescription = stringResource(androidx.appcompat.R.string.abc_action_bar_up_description),
        )
    }
}

/** Collects a preference flow, starting from the blocking read so the first frame is right. */
@Composable
fun <T> prefsState(flow: () -> Flow<T>, initial: () -> T): State<T> {
    val remembered = remember { flow() }
    return remembered.collectAsStateWithLifecycle(initialValue = remember { initial() })
}

/** One row surface in a [com.nvllz.stepsy.fork.common.Group], with its position's corners. */
@Composable
fun GroupRow(
    shape: Shape,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable () -> Unit,
) {
    Surface(shape = shape, color = color, modifier = modifier.fillMaxWidth()) {
        Box(Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
            content()
        }
    }
}

/** A row that opens something: a sheet, a screen, a link. */
fun GroupScope.link(
    title: String,
    summary: String? = null,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
    onClick: (() -> Unit)?,
) = pressable { shape, touches ->
    GroupRow(
        shape,
        Modifier.clip(shape).let {
            if (onClick != null) it.clickable(touches, LocalIndication.current, enabled, role = Role.Button, onClick = onClick) else it
        },
    ) {
        ListRow(title, Modifier.alpha(if (enabled) 1f else 0.38f), summary = summary, icon = icon, trailing = trailing)
    }
}

/** A row with a switch; the whole row toggles it. */
fun GroupScope.toggle(
    title: String,
    summary: String? = null,
    @DrawableRes icon: Int? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) = pressable { shape, touches ->
    GroupRow(
        shape,
        Modifier.clip(shape).toggleable(checked, touches, LocalIndication.current, enabled, Role.Switch, withToggleHaptic(onCheckedChange)),
    ) {
        ListRow(title, Modifier.alpha(if (enabled) 1f else 0.38f), summary = summary, icon = icon) {
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

/** A value with a label for [ConnectedChoice]. */
data class ChoiceOption<T>(val value: T, val label: String, @DrawableRes val icon: Int? = null)

/** Connected toggle buttons, one of which is selected: the M3 Expressive button group. */
@Composable
fun <T> ConnectedChoice(
    options: List<ChoiceOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    uncheckedContainer: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val colors = ToggleButtonDefaults.colors(containerColor = uncheckedContainer)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { i, option ->
            ToggleButton(
                checked = option.value == selected,
                onCheckedChange = { onSelect(option.value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = colors,
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                if (option.icon != null) {
                    Icon(painterResource(option.icon), null, Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                }
                Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A bottom sheet with one radio row per option. Picking one closes the sheet. */
@Composable
fun <T> ChoiceSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    description: String? = null,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        ChoiceSheetContent(title, options, selected, description) { value ->
            scope.launch { state.hide() }.invokeOnCompletion { onSelect(value) }
        }
    }
}

@Composable
fun <T> ChoiceSheetContent(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    description: String? = null,
    onSelect: (T) -> Unit,
) {
    val start = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val listState = rememberLazyListState(if (start > 4) start - 2 else 0)
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        SheetHeader(title, description)
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 480.dp),
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(options.size) { i ->
                val (value, label) = options[i]
                val active = value == selected
                val touches = remember { MutableInteractionSource() }
                val shape = pressedGroupShape(i, options.size, touches)
                val color by animateColorAsState(
                    if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "choiceRow",
                )
                Surface(
                    shape = shape,
                    color = color,
                    modifier = Modifier.fillMaxWidth().clip(shape)
                        .selectable(active, touches, LocalIndication.current, role = Role.RadioButton) { onSelect(value) },
                ) {
                    Row(Modifier.heightIn(min = 56.dp).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        RadioButton(selected = active, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
fun SheetHeader(title: String, description: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (description != null) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** One input of a [NumberSheet]. */
data class NumberInput(val initial: String, val suffix: String? = null, val allowDecimal: Boolean = false)

/** A bottom sheet with one or more number fields and a save button. */
@Composable
fun NumberSheet(
    title: String,
    inputs: List<NumberInput>,
    isValid: (List<String>) -> Boolean,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    description: String? = null,
    placeholder: String? = null,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        NumberSheetContent(
            title, inputs, isValid, description, placeholder,
            onCancel = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } },
            onConfirm = { values -> scope.launch { state.hide() }.invokeOnCompletion { onConfirm(values) } },
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        )
    }
}

@Composable
fun NumberSheetContent(
    title: String,
    inputs: List<NumberInput>,
    isValid: (List<String>) -> Boolean,
    description: String? = null,
    placeholder: String? = null,
    onCancel: () -> Unit,
    onConfirm: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = true,
) {
    val values = remember {
        mutableStateListOf(*inputs.map { TextFieldValue(it.initial, TextRange(it.initial.length)) }.toTypedArray())
    }
    val texts = values.map { it.text.trim() }
    val valid = isValid(texts)
    val focus = remember { FocusRequester() }
    if (requestFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        SheetHeader(title, description)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            inputs.forEachIndexed { i, input ->
                OutlinedTextField(
                    value = values[i],
                    onValueChange = { next ->
                        val filtered = next.text.filter { c -> c.isDigit() || (input.allowDecimal && (c == '.' || c == ',')) }.take(7)
                        values[i] = next.copy(text = filtered, selection = TextRange(filtered.length))
                    },
                    textStyle = MaterialTheme.typography.headlineMedium,
                    suffix = input.suffix?.let { { Text(it, style = MaterialTheme.typography.titleMedium) } },
                    placeholder = placeholder?.let { { Text(it, style = MaterialTheme.typography.headlineMedium) } },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (input.allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
                    ),
                    modifier = Modifier.weight(1f).let { if (i == 0) it.focusRequester(focus) else it },
                )
            }
        }
        SheetButtons(
            confirm = stringResource(R.string.fork_settings_save),
            onConfirm = { if (valid) onConfirm(texts) },
            confirmEnabled = valid,
            onCancel = onCancel,
        )
    }
}

/** Cancel and confirm, end-aligned, as at the bottom of a sheet. */
@Composable
fun SheetButtons(
    confirm: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    confirmEnabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(android.R.string.cancel))
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(confirm)
        }
    }
}

/** M3 time picker in a dialog, dial or keyboard, following the system's 12/24-hour setting. */
@Composable
fun ForkTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val state = rememberTimePickerState(initialHour, initialMinute, DateFormat.is24HourFormat(ctx))
    val compact = LocalConfiguration.current.screenHeightDp < 560
    var mode by remember { mutableStateOf(if (compact) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker) }
    TimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(title) },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = {
                    mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
                },
                displayMode = mode,
            )
        },
    ) {
        if (mode == TimePickerDisplayMode.Picker) TimePicker(state = state) else TimeInput(state = state)
    }
}

/** Space between groups of rows. */
@Composable
fun GroupGap() = Spacer(Modifier.height(8.dp))
