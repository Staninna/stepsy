@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import com.nvllz.stepsy.ui.MainActivity
import com.nvllz.stepsy.ui.components.LocalToast
import com.nvllz.stepsy.ui.components.ToastKind
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.BackupExport
import com.nvllz.stepsy.util.BackupImport
import com.nvllz.stepsy.util.BackupScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ForkBackup"

/** What the backup page shows. [frequency] is in days, 0 is off. */
internal data class BackupState(
    val frequency: Int = 0,
    val nextBackup: Pair<String, String>? = null,
    val retention: Int = 3,
    val locationPath: String? = null,
    val busy: Boolean = false,
    val choosingFrequency: Boolean = false,
    val pendingImport: BackupImport.Format? = null,
)

internal class BackupActions(
    val import: () -> Unit = {},
    val confirmImport: () -> Unit = {},
    val cancelImport: () -> Unit = {},
    val openFrequency: () -> Unit = {},
    val closeFrequency: () -> Unit = {},
    val setFrequency: (Int) -> Unit = {},
    val setRetention: (Int) -> Unit = {},
    val chooseLocation: () -> Unit = {},
    val exportFull: () -> Unit = {},
    val exportCsv: () -> Unit = {},
)

/** Backup page, wired to upstream's BackupImport, BackupExport and BackupScheduler. Hooked from BackupActivity. */
@Composable
fun ForkBackupScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    val storedFrequency by prefsState({ AppPreferences.backupFrequencyFlow() }, { AppPreferences.backupFrequency })
    val storedRetention by prefsState({ AppPreferences.backupRetentionFlow() }, { AppPreferences.backupRetention })
    val locationUri by prefsState({ AppPreferences.backupLocationUriFlow() }, { AppPreferences.backupLocationUri })

    var pendingFrequency by remember { mutableStateOf<Int?>(null) }
    var pendingRetention by remember { mutableStateOf<Int?>(null) }
    val frequency = pendingFrequency ?: storedFrequency
    val retention = pendingRetention ?: storedRetention

    var resumeTick by remember { mutableIntStateOf(0) }
    var scheduleTick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumeTick++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val locationUsable = remember(locationUri, resumeTick) {
        val uri = locationUri
        uri != null && ctx.contentResolver.persistedUriPermissions.any { it.uri == Uri.parse(uri) && it.isWritePermission }
    }
    val locationSet = locationUri != null && locationUsable

    // Upstream behavior: a revoked folder clears the location and turns auto backup off.
    LaunchedEffect(locationUri, resumeTick) {
        val uri = locationUri
        if (uri == null || locationUsable) return@LaunchedEffect
        BackupScheduler.cancelBackup(ctx)
        AppPreferences.dataStore.edit { prefs ->
            if (prefs[AppPreferences.PreferenceKeys.BACKUP_LOCATION_URI] == uri) {
                prefs.remove(AppPreferences.PreferenceKeys.BACKUP_LOCATION_URI)
                prefs[AppPreferences.PreferenceKeys.BACKUP_FREQUENCY] = "0"
            }
        }
    }

    var choosingFrequency by rememberSaveable { mutableStateOf(false) }
    var frequencyAfterLocation by rememberSaveable { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportFormat by remember { mutableStateOf<BackupImport.Format?>(null) }
    var exportFull by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && picked != null) {
            scope.launch {
                val wanted = frequencyAfterLocation
                frequencyAfterLocation = false
                if (updateBackupLocation(ctx, picked)) {
                    BackupScheduler.ensureBackupScheduled(ctx)
                    scheduleTick++
                    if (wanted) choosingFrequency = true
                } else if (wanted) {
                    toast.show(ctx.getString(R.string.backup_location_required), ToastKind.ERROR)
                }
            }
        } else if (frequencyAfterLocation) {
            frequencyAfterLocation = false
            toast.show(ctx.getString(R.string.backup_location_required), ToastKind.ERROR)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                when (val format = withContext(Dispatchers.IO) { BackupImport.detectFormat(ctx, uri) }) {
                    BackupImport.Format.UNSUPPORTED -> toast.show(ctx.getString(R.string.import_unsupported), ToastKind.ERROR)
                    BackupImport.Format.INVALID -> toast.show(ctx.getString(R.string.import_invalid_file), ToastKind.ERROR)
                    else -> {
                        pendingImportUri = uri
                        pendingImportFormat = format
                    }
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                busy = true
                val ok = withContext(Dispatchers.IO) { exportToUri(ctx, uri, exportFull) }
                busy = false
                if (ok) toast.show(ctx.getString(R.string.manual_backup_successful), ToastKind.SUCCESS)
                else toast.show(ctx.getString(R.string.cannot_open_file), ToastKind.ERROR)
            }
        }
    }

    fun promptExport(full: Boolean) {
        exportFull = full
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())
        exportLauncher.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (full) "application/json" else "text/csv"
            putExtra(Intent.EXTRA_TITLE, "stepsy_$stamp.${if (full) "json" else "csv"}")
            locationUri?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(it)) }
        })
    }

    fun promptLocation(thenFrequency: Boolean) {
        frequencyAfterLocation = thenFrequency
        locationLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        })
    }

    fun runImport(uri: Uri) {
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) {
                try {
                    BackupImport.importAndClear(ctx, uri)
                } catch (e: Exception) {
                    Log.e(TAG, "Import failed", e)
                    BackupImport.Result.Failed
                }
            }
            busy = false
            when (result) {
                is BackupImport.Result.Failed -> toast.show(ctx.getString(R.string.cannot_open_file), ToastKind.ERROR)
                is BackupImport.Result.Unsupported -> toast.show(ctx.getString(R.string.import_unsupported), ToastKind.ERROR)
                is BackupImport.Result.Imported -> {
                    val todayNote = if (result.todaySteps > 0) ctx.getString(R.string.today_steps_set, result.todaySteps) else ""
                    toast.show(ctx.getString(R.string.import_result, result.rows, result.failed, todayNote), ToastKind.SUCCESS)
                    restartApp(ctx)
                }
            }
        }
    }

    val locationPath = remember(locationUri) {
        locationUri?.let { runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(it)).substringAfter(':', "") }.getOrDefault("") }
    }
    val nextBackup = remember(resumeTick, scheduleTick, frequency, locationSet) {
        val time = BackupScheduler.getNextBackupTime(ctx)
        if (frequency > 0 && locationSet && time > 0L) {
            SimpleDateFormat(AppPreferences.dateFormatString, Locale.getDefault()).format(Date(time)) to
                android.text.format.DateFormat.getTimeFormat(ctx).format(time)
        } else {
            null
        }
    }

    val state = BackupState(
        frequency = frequency,
        nextBackup = nextBackup,
        retention = retention,
        locationPath = locationPath,
        busy = busy,
        choosingFrequency = choosingFrequency,
        pendingImport = pendingImportFormat.takeIf { pendingImportUri != null },
    )
    val actions = BackupActions(
        import = { importLauncher.launch(BackupImport.pickerIntent()) },
        confirmImport = {
            val uri = pendingImportUri
            pendingImportUri = null
            pendingImportFormat = null
            uri?.let(::runImport)
        },
        cancelImport = {
            pendingImportUri = null
            pendingImportFormat = null
        },
        openFrequency = { if (locationSet) choosingFrequency = true else promptLocation(thenFrequency = true) },
        closeFrequency = { choosingFrequency = false },
        setFrequency = { value ->
            choosingFrequency = false
            if (value != frequency) {
                pendingFrequency = value
                scope.launch {
                    AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.BACKUP_FREQUENCY] = value.toString() }
                    BackupScheduler.cancelBackup(ctx)
                    BackupScheduler.scheduleBackup(ctx)
                    scheduleTick++
                    pendingFrequency = null
                }
            }
        },
        setRetention = { value ->
            if (value != retention) {
                pendingRetention = value
                scope.launch {
                    AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.BACKUP_RETENTION_COUNT] = value }
                    if (frequency > 0) BackupScheduler.scheduleImmediateCleanup(ctx)
                    pendingRetention = null
                }
            }
        },
        chooseLocation = { promptLocation(thenFrequency = false) },
        exportFull = { promptExport(full = true) },
        exportCsv = { promptExport(full = false) },
    )

    BackupContent(state, actions, onBack)
}

@Composable
internal fun BackupContent(state: BackupState, actions: BackupActions, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s: (Int) -> String = ctx::getString
    val frequencies = remember(ctx) {
        ctx.resources.getStringArray(R.array.backup_frequency_entries)
            .zip(ctx.resources.getStringArray(R.array.backup_frequency_values)) { label, value -> value.toInt() to label }
    }
    val frequencyLabel = frequencies.firstOrNull { it.first == state.frequency }?.second ?: state.frequency.toString()
    val frequencySummary = state.nextBackup?.let { (date, time) -> ctx.getString(R.string.next_backup_summary, frequencyLabel, date, time) }
        ?: frequencyLabel

    ForkPage(stringResource(R.string.header_data_backup), onBack) {
        BackupHero(state, frequencyLabel, onClick = actions.openFrequency)

        SectionTitle(s(R.string.section_import))
        Group {
            link(s(R.string.section_import), s(R.string.import_data_summary), R.drawable.ic_import, enabled = !state.busy, onClick = actions.import)
        }

        SectionTitle(s(R.string.section_export))
        Group {
            link(s(R.string.backup_frequency), frequencySummary, R.drawable.ic_frequency, onClick = actions.openFrequency)
            if (state.frequency > 0) {
                custom { shape ->
                    GroupRow(shape) {
                        Column {
                            Text(s(R.string.backup_retention_count), style = MaterialTheme.typography.titleMedium)
                            ConnectedChoice(
                                listOf(ChoiceOption(0, s(R.string.backup_retention_all))) + (1..5).map { ChoiceOption(it, it.toString()) },
                                selected = state.retention.takeIf { it in 0..5 },
                                onSelect = actions.setRetention,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
            link(
                s(R.string.backup_location),
                state.locationPath?.ifEmpty { "/" } ?: s(R.string.backup_location_not_set),
                R.drawable.ic_location,
                onClick = actions.chooseLocation,
            )
            link(s(R.string.manual_backup), s(R.string.backup_all_summary), R.drawable.ic_export, enabled = !state.busy, onClick = actions.exportFull)
        }

        SectionTitle(s(R.string.section_legacy))
        Group {
            link(s(R.string.legacy_export_title), s(R.string.legacy_export_summary), R.drawable.ic_export_csv, enabled = !state.busy, onClick = actions.exportCsv)
        }
    }

    if (state.choosingFrequency) {
        ChoiceSheet(s(R.string.backup_frequency), frequencies, state.frequency, actions.setFrequency, actions.closeFrequency)
    }
    state.pendingImport?.let { format -> ImportWarning(format, actions.confirmImport, actions.cancelImport) }
}

@Composable
internal fun ImportWarning(format: BackupImport.Format?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ShapeBadge(
                R.drawable.ic_import,
                polygon = MaterialShapes.Cookie6Sided,
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
                size = 56.dp,
            )
        },
        title = { Text(stringResource(R.string.import_warning_title)) },
        text = {
            Text(
                stringResource(
                    when (format) {
                        null -> R.string.import_warning_message
                        BackupImport.Format.FULL -> R.string.import_warning_full
                        else -> R.string.import_warning_csv
                    },
                ),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.fork_backup_replace)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** Auto backup status: frequency and next run, or a loading indicator while an import or export runs. */
@Composable
private fun BackupHero(state: BackupState, frequencyLabel: String, onClick: () -> Unit) {
    val on = state.frequency > 0
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.extraLarge).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                AnimatedContent(state.busy, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "backupBusy") { busy ->
                    if (busy) {
                        LoadingIndicator(Modifier.size(72.dp))
                    } else {
                        ShapeBadge(
                            R.drawable.ic_auto_backups,
                            polygon = if (on) MaterialShapes.Cookie12Sided else MaterialShapes.Pentagon,
                            container = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                            content = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                            size = 72.dp,
                        )
                    }
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.fork_backup_auto), style = MaterialTheme.typography.labelLarge)
                Text(
                    if (state.busy) stringResource(R.string.fork_backup_working) else if (on) frequencyLabel else stringResource(R.string.fork_backup_off),
                    style = MaterialTheme.typography.headlineSmall,
                )
                val detail = when {
                    state.busy -> null
                    state.nextBackup != null -> stringResource(R.string.fork_backup_next, state.nextBackup.first, state.nextBackup.second)
                    !on -> stringResource(R.string.fork_backup_off_hint)
                    else -> null
                }
                AnimatedVisibility(detail != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Text(detail.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private suspend fun updateBackupLocation(ctx: Context, uri: Uri): Boolean = try {
    ctx.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
    AppPreferences.dataStore.edit { it[AppPreferences.PreferenceKeys.BACKUP_LOCATION_URI] = uri.toString() }
    true
} catch (e: Exception) {
    Log.e(TAG, "Could not keep access to the backup folder", e)
    false
}

private fun exportToUri(ctx: Context, uri: Uri, full: Boolean): Boolean = try {
    val stream = ctx.contentResolver.openOutputStream(uri)
    if (stream == null) {
        false
    } else {
        stream.use { if (full) BackupExport.writeFull(ctx, it) else BackupExport.writeCsv(ctx, it) }
        true
    }
} catch (e: Exception) {
    Log.e(TAG, "Manual export failed", e)
    false
}

private fun restartApp(ctx: Context) {
    ctx.startActivity(
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
    (ctx as? Activity)?.finishAffinity()
}

