package com.crow.module_main.ui.compose.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.module_main.R
import com.crow.module_main.backup.AutoBackupExportResult
import com.crow.module_main.backup.AutoBackupLastResult
import com.crow.module_main.backup.AutoBackupPolicy
import com.crow.module_main.backup.AutoBackupRepository
import com.crow.module_main.backup.AutoBackupUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun AutoBackupSettings() {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    var uiState by remember { mutableStateOf(AutoBackupUiState()) }
    var loaded by remember { mutableStateOf(false) }
    var settingsBusy by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var selectedBackup by remember { mutableStateOf<String?>(null) }
    var pendingExportName by remember { mutableStateOf<String?>(null) }
    var showIntroDialog by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }

    fun applySettingsChange(change: () -> Boolean) {
        scope.launch {
            settingsBusy = true
            actionError = null
            try {
                val (ok, newState) =
                    withContext(Dispatchers.IO) {
                        val result = change()
                        result to AutoBackupRepository.loadUiState(appContext)
                    }
                uiState = newState
                if (!ok) {
                    actionError = context.getString(R.string.auto_backup_schedule_failed)
                }
            } catch (e: Exception) {
                actionError = context.getString(R.string.auto_backup_action_failed)
            } finally {
                settingsBusy = false
            }
        }
    }

    fun runBackupNow() {
        if (backupBusy) {
            return
        }
        scope.launch {
            backupBusy = true
            actionError = null
            exportMessage = null
            exportFailed = false
            try {
                val newState =
                    withContext(Dispatchers.IO) {
                        AutoBackupRepository.performBackup(appContext)
                        AutoBackupRepository.loadUiState(appContext)
                    }
                uiState = newState
                selectedBackup = newState.backups.firstOrNull()?.name
            } catch (e: Exception) {
                actionError = context.getString(R.string.auto_backup_action_failed)
            } finally {
                backupBusy = false
            }
        }
    }

    val createDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val fileName = pendingExportName
            pendingExportName = null
            if (uri != null && fileName != null) {
                scope.launch {
                    exporting = true
                    exportMessage = null
                    exportFailed = false
                    try {
                        val result =
                            withContext(Dispatchers.IO) {
                                AutoBackupRepository.exportBackup(appContext, fileName, uri)
                            }
                        val failed = result is AutoBackupExportResult.Failure
                        val messageRes =
                            if (failed) {
                                R.string.auto_backup_export_failed
                            } else {
                                R.string.auto_backup_export_success
                            }
                        exportFailed = failed
                        exportMessage = context.getString(messageRes)
                    } catch (e: Exception) {
                        exportFailed = true
                        exportMessage = context.getString(R.string.auto_backup_export_failed)
                    } finally {
                        exporting = false
                    }
                }
            }
        }

    LaunchedEffect(appContext) {
        try {
            val newState =
                withContext(Dispatchers.IO) {
                    AutoBackupRepository.reconcile(appContext)
                    AutoBackupRepository.loadUiState(appContext)
                }
            uiState = newState
            selectedBackup = newState.backups.firstOrNull()?.name
        } catch (e: Exception) {
            actionError = context.getString(R.string.auto_backup_action_failed)
        } finally {
            loaded = true
        }
    }

    val controlsEnabled = loaded && !settingsBusy && !backupBusy && !exporting
    val exportTarget =
        selectedBackup?.takeIf { name ->
            uiState.backups.any { it.name == name }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.auto_backup_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.auto_backup_storage_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.auto_backup_enable),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.auto_backup_enable_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = uiState.settings.enabled,
                onCheckedChange = { checked ->
                    if (checked && !uiState.settings.introAcknowledged) {
                        showIntroDialog = true
                    } else {
                        applySettingsChange {
                            AutoBackupRepository.setEnabled(appContext, checked, false)
                        }
                    }
                },
                enabled = controlsEnabled,
            )
        }
        AutoBackupLastStatus(loaded = loaded, last = uiState.lastResult)
        Text(
            text = stringResource(R.string.auto_backup_interval_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        AutoBackupOptionSelector(
            options = AutoBackupPolicy.INTERVAL_DAY_OPTIONS,
            selected = uiState.settings.intervalDays,
            enabled = controlsEnabled,
            optionLabel = { days ->
                pluralStringResource(R.plurals.auto_backup_interval_option, days, days)
            },
            onSelect = { days ->
                applySettingsChange {
                    AutoBackupRepository.setIntervalDays(appContext, days)
                }
            },
        )
        Text(
            text = stringResource(R.string.auto_backup_retention_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        AutoBackupOptionSelector(
            options = AutoBackupPolicy.RETENTION_OPTIONS,
            selected = uiState.settings.retentionCount,
            enabled = controlsEnabled,
            optionLabel = { count -> count.toString() },
            onSelect = { count ->
                applySettingsChange {
                    AutoBackupRepository.setRetentionCount(appContext, count)
                    true
                }
            },
        )
        Button(
            onClick = { runBackupNow() },
            enabled = controlsEnabled,
        ) {
            Text(
                text =
                    stringResource(
                        if (backupBusy) {
                            R.string.auto_backup_backing_up
                        } else {
                            R.string.auto_backup_backup_now
                        },
                    ),
            )
        }
        val currentActionError = actionError
        if (currentActionError != null) {
            Text(
                text = currentActionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            text = stringResource(R.string.auto_backup_recent_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (loaded) {
            if (uiState.backups.isEmpty()) {
                Text(
                    text = stringResource(R.string.auto_backup_recent_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(R.string.auto_backup_recent_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.backups.forEach { backup ->
                    val selected = selectedBackup == backup.name
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = controlsEnabled) {
                                    selectedBackup = backup.name
                                    exportMessage = null
                                    exportFailed = false
                                },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            enabled = controlsEnabled,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatBackupTime(backup.lastModifiedMs),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = backup.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val target = exportTarget
                if (target != null) {
                    exportMessage = null
                    exportFailed = false
                    pendingExportName = target
                    createDocumentLauncher.launch(target)
                }
            },
            enabled = controlsEnabled && exportTarget != null,
        ) {
            Text(
                text =
                    stringResource(
                        if (exporting) {
                            R.string.auto_backup_exporting
                        } else {
                            R.string.auto_backup_export_selected
                        },
                    ),
            )
        }
        val currentExportMessage = exportMessage
        if (currentExportMessage != null) {
            val messageColor =
                if (exportFailed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            Text(
                text = currentExportMessage,
                style = MaterialTheme.typography.bodySmall,
                color = messageColor,
            )
        }
    }

    if (showIntroDialog) {
        AlertDialog(
            onDismissRequest = { showIntroDialog = false },
            title = {
                Text(stringResource(R.string.auto_backup_intro_title))
            },
            text = {
                Text(stringResource(R.string.auto_backup_intro_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showIntroDialog = false
                        applySettingsChange {
                            AutoBackupRepository.setEnabled(appContext, true, true)
                        }
                    },
                ) {
                    Text(stringResource(R.string.auto_backup_intro_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showIntroDialog = false }) {
                    Text(stringResource(R.string.auto_backup_intro_cancel))
                }
            },
        )
    }
}

@Composable
private fun AutoBackupLastStatus(
    loaded: Boolean,
    last: AutoBackupLastResult?,
) {
    if (!loaded) {
        Text(
            text = stringResource(R.string.auto_backup_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (last == null) {
        Text(
            text = stringResource(R.string.auto_backup_last_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val timeText = formatBackupTime(last.timeMs)
    if (last.success) {
        Text(
            text = stringResource(R.string.auto_backup_last_success, timeText),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val hasOmitted = last.omittedFonts > 0 || last.omittedBackground
        val omittedText =
            when {
                last.omittedFonts > 0 && last.omittedBackground ->
                    stringResource(
                        R.string.auto_backup_omitted_both,
                        last.omittedFonts,
                    )
                last.omittedFonts > 0 ->
                    stringResource(
                        R.string.auto_backup_omitted_fonts,
                        last.omittedFonts,
                    )
                last.omittedBackground ->
                    stringResource(R.string.auto_backup_omitted_background)
                else -> stringResource(R.string.auto_backup_omitted_complete)
            }
        val statusColor =
            if (hasOmitted) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        Text(
            text = omittedText,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
        )
    } else {
        val reason = last.errorMessage?.takeIf { it.isNotBlank() }
        val failureText =
            if (reason != null) {
                stringResource(
                    R.string.auto_backup_last_failed_reason,
                    timeText,
                    reason,
                )
            } else {
                stringResource(R.string.auto_backup_last_failed, timeText)
            }
        Text(
            text = failureText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun AutoBackupOptionSelector(
    options: List<Int>,
    selected: Int,
    enabled: Boolean,
    optionLabel: @Composable (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { value ->
            Row(
                modifier = Modifier.clickable(enabled = enabled) { onSelect(value) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selected == value,
                    onClick = null,
                    enabled = enabled,
                )
                Text(
                    text = optionLabel(value),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun formatBackupTime(timeMs: Long): String {
    val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    return formatter.format(Date(timeMs))
}
