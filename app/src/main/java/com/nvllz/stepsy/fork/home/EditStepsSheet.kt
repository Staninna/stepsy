@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.ShapeBadge

/** Edits the viewed day's step count in a bottom sheet; lowering it asks first. */
@Composable
internal fun EditStepsSheet(current: Int, dateLabel: String, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        EditStepsContent(
            current = current,
            dateLabel = dateLabel,
            onSave = { onSave(it); onDismiss() },
            onCancel = onDismiss,
            modifier = Modifier.navigationBarsPadding().imePadding(),
        )
    }
}

@Composable
internal fun EditStepsContent(
    current: Int,
    dateLabel: String,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    var confirmLower by rememberSaveable { mutableStateOf<Int?>(null) }
    val value = text.toIntOrNull()
    fun submit() {
        val n = value ?: return
        if (n < current) confirmLower = n else onSave(n)
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                R.drawable.ic_fork_home_edit,
                polygon = MaterialShapes.Clover4Leaf,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(stringResource(R.string.fork_home_edit_title), style = MaterialTheme.typography.headlineSmall)
                Text(dateLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { input -> text = input.filter(Char::isDigit).take(7) },
            label = { Text(stringResource(R.string.fork_home_edit_field)) },
            singleLine = true,
            isError = value == null,
            supportingText = if (value == null) {
                { Text(stringResource(R.string.invalid_step_count)) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            textStyle = MaterialTheme.typography.headlineSmall,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
            Button(onClick = ::submit, enabled = value != null) { Text(stringResource(R.string.fork_home_save)) }
        }
    }

    confirmLower?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmLower = null },
            title = { Text(stringResource(R.string.fork_home_confirm_lower_title)) },
            text = { Text(stringResource(R.string.confirm_decrease_message)) },
            confirmButton = {
                TextButton(onClick = { confirmLower = null; onSave(n) }) { Text(stringResource(R.string.fork_home_confirm_lower)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLower = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}
