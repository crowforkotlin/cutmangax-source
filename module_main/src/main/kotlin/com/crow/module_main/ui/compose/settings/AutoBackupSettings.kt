package com.crow.module_main.ui.compose.settings

import android.content.SharedPreferences
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.module_main.R
import com.crow.module_main.backup.AutoBackupCloud
import com.crow.module_main.backup.AutoBackupCloudState
import com.crow.module_main.backup.AutoBackupCloudStatus
import com.crow.module_main.backup.AutoBackupExportResult
import com.crow.module_main.backup.AutoBackupLastResult
import com.crow.module_main.backup.AutoBackupPolicy
import com.crow.module_main.backup.AutoBackupRepository
import com.crow.module_main.backup.AutoBackupUiState
import kotlinx.coroutines.CancellationException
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
    var cloudState by remember { mutableStateOf<AutoBackupCloudState?>(null) }
    var cloudBusy by remember { mutableStateOf(false) }
    var cloudNotice by remember { mutableStateOf<Int?>(null) }
    var cloudConfirm by remember { mutableStateOf<AutoBackupCloudState?>(null) }
    var cloudRevision by remember { mutableStateOf(0) }

    DisposableEffect(appContext) {
        val preferences = AutoBackupCloud.observePreferences(appContext)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> cloudRevision++ }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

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

    suspend fun loadCloudState(): AutoBackupCloudState? =
        try {
            AutoBackupCloud.state(appContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    LaunchedEffect(cloudRevision) {
        if (loaded) cloudState = withContext(Dispatchers.IO) { loadCloudState() }
    }

    fun runCloud(
        operation: CloudOperation,
        expected: AutoBackupCloudState? = null,
    ) {
        if (cloudBusy || (operation == CloudOperation.CHECK && !loaded)) return
        cloudBusy = true
        cloudConfirm = null
        cloudNotice = null
        scope.launch {
            try {
                val (accepted, latest) =
                    withContext(Dispatchers.IO) {
                        val accepted =
                            try {
                                when (operation) {
                                    CloudOperation.CHECK -> null
                                    CloudOperation.DISABLE -> {
                                        AutoBackupCloud.disable(appContext)
                                        true
                                    }
                                    CloudOperation.ENABLE ->
                                        expected?.let { AutoBackupCloud.enable(appContext, it) }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                false
                            }
                        accepted to loadCloudState()
                    }
                cloudState = latest
                val needsConfirm =
                    operation == CloudOperation.CHECK &&
                        latest != null &&
                        latest.host != null &&
                        (!latest.enabled || latest.status == AutoBackupCloudStatus.CONFIG_CHANGED)
                if (needsConfirm) {
                    cloudConfirm = latest
                }
                cloudNotice =
                    when {
                        latest == null -> R.string.auto_backup_cloud_state_unavailable
                        latest.host == null && operation != CloudOperation.DISABLE -> null
                        needsConfirm -> null
                        operation == CloudOperation.CHECK -> null
                        operation == CloudOperation.DISABLE && !latest.enabled -> null
                        operation == CloudOperation.DISABLE ->
                            R.string.auto_backup_cloud_enable_failed
                        latest.status == AutoBackupCloudStatus.CONFIG_CHANGED ||
                            latest.binding != expected?.binding ||
                            latest.host != expected?.host ->
                            R.string.auto_backup_cloud_config_changed_again
                        latest.enabled && accepted == true -> null
                        else -> R.string.auto_backup_cloud_enable_failed
                    }
            } finally {
                cloudBusy = false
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
            val (newState, newCloudState) =
                withContext(Dispatchers.IO) {
                    AutoBackupRepository.reconcile(appContext)
                    val localState = AutoBackupRepository.loadUiState(appContext)
                    localState to loadCloudState()
                }
            uiState = newState
            cloudState = newCloudState
            selectedBackup = newState.backups.firstOrNull()?.name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cloudState = null
            actionError = context.getString(R.string.auto_backup_action_failed)
        } finally {
            loaded = true
        }
    }

    val controlsEnabled =
        loaded && !settingsBusy && !backupBusy && !exporting && !cloudBusy
    // 日期格式化器只创建一次，避免每次重组或列表项渲染都新建
    val dateFormatter =
        remember {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        }
    val recentLabels =
        remember(uiState.backups, context, dateFormatter) {
            uiState.backups.map { backup ->
                val time = formatBackupTime(backup.lastModifiedMs, dateFormatter)
                val size = Formatter.formatFileSize(context, backup.sizeBytes)
                "$time · $size"
            }
        }
    // 未手动选择或原选择已失效时默认使用最近一份备份
    val selectedBackupName =
        selectedBackup?.takeIf { name ->
            uiState.backups.any { it.name == name }
        }
    val exportTarget = selectedBackupName ?: uiState.backups.firstOrNull()?.name
    val selectedBackupIndex =
        uiState.backups.indexOfFirst { it.name == exportTarget }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
    ) {
        // 分组标题上方用分割线衔接，根容器仅保留底部间距，避免顶部多出 8dp
        SettingDivider()
        SettingSectionTitle(text = stringResource(R.string.auto_backup_title))
        SettingSwitchRow(
            title = stringResource(R.string.auto_backup_enable),
            description = stringResource(R.string.auto_backup_enable_summary),
            checked = uiState.settings.enabled,
            enabled = controlsEnabled,
            onCheckedChange = { checked ->
                if (checked && !uiState.settings.introAcknowledged) {
                    showIntroDialog = true
                } else {
                    applySettingsChange {
                        AutoBackupRepository.setEnabled(appContext, checked, false)
                    }
                }
            },
        )
        Text(
            text = stringResource(R.string.auto_backup_storage_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
        )
        AutoBackupLastStatus(
            loaded = loaded,
            last = uiState.lastResult,
            dateFormatter = dateFormatter,
        )
        SettingDivider()
        val intervalOptions =
            AutoBackupPolicy.INTERVAL_DAY_OPTIONS.map { days ->
                pluralStringResource(R.plurals.auto_backup_interval_option, days, days)
            }
        SettingSelectRow(
            title = stringResource(R.string.auto_backup_interval_title),
            value =
                pluralStringResource(
                    R.plurals.auto_backup_interval_option,
                    uiState.settings.intervalDays,
                    uiState.settings.intervalDays,
                ),
            options = intervalOptions,
            enabled = controlsEnabled,
            onSelect = { index ->
                val days = AutoBackupPolicy.INTERVAL_DAY_OPTIONS.getOrNull(index)
                if (days != null) {
                    applySettingsChange {
                        AutoBackupRepository.setIntervalDays(appContext, days)
                    }
                }
            },
        )
        val retentionOptions =
            AutoBackupPolicy.RETENTION_OPTIONS.map { count ->
                pluralStringResource(R.plurals.auto_backup_retention_option, count, count)
            }
        SettingSelectRow(
            title = stringResource(R.string.auto_backup_retention_title),
            value =
                pluralStringResource(
                    R.plurals.auto_backup_retention_option,
                    uiState.settings.retentionCount,
                    uiState.settings.retentionCount,
                ),
            options = retentionOptions,
            enabled = controlsEnabled,
            onSelect = { index ->
                val count = AutoBackupPolicy.RETENTION_OPTIONS.getOrNull(index)
                if (count != null) {
                    applySettingsChange {
                        AutoBackupRepository.setRetentionCount(appContext, count)
                        true
                    }
                }
            },
        )
        SettingDivider()
        SettingSectionTitle(text = stringResource(R.string.auto_backup_cloud_title))
        val cloud = cloudState
        val cloudActive =
            cloud?.enabled == true &&
                cloud.host != null &&
                cloud.status != AutoBackupCloudStatus.CONFIG_CHANGED
        SettingSwitchRow(
            title = stringResource(R.string.auto_backup_cloud_enable),
            description = stringResource(R.string.auto_backup_cloud_enable_summary),
            checked = cloudActive,
            enabled = controlsEnabled,
            onCheckedChange = { runCloud(if (it) CloudOperation.CHECK else CloudOperation.DISABLE) },
        )
        AutoBackupCloudStatusText(loaded, cloudBusy, cloud, dateFormatter)
        cloudNotice?.let { notice ->
            Text(
                text = stringResource(notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        SettingDivider()
        SettingSectionTitle(text = stringResource(R.string.auto_backup_recent_title))
        if (loaded) {
            if (uiState.backups.isEmpty()) {
                Text(
                    text = stringResource(R.string.auto_backup_recent_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                )
            } else {
                SettingSelectRow(
                    title = stringResource(R.string.auto_backup_recent_select),
                    value = recentLabels.getOrElse(selectedBackupIndex) { recentLabels.first() },
                    options = recentLabels,
                    enabled = controlsEnabled,
                    stackedValue = true,
                    onSelect = { index ->
                        uiState.backups.getOrNull(index)?.let { backup ->
                            selectedBackup = backup.name
                            exportMessage = null
                            exportFailed = false
                        }
                    },
                )
                Text(
                    text = stringResource(R.string.auto_backup_recent_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }
        // 窄屏大字或长英文下改为上下排列的全宽按钮，避免两个按钮水平挤压
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { runBackupNow() },
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth(),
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
            if (loaded && uiState.backups.isNotEmpty()) {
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
                    modifier = Modifier.fillMaxWidth(),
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
            }
        }
        val currentActionError = actionError
        if (currentActionError != null) {
            Text(
                text = currentActionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp),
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp),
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

    val confirming = cloudConfirm
    val confirmingHost = confirming?.host
    if (confirming != null && confirmingHost != null) {
        // 取消或退出对话框只关闭确认，不授权开启，避免误触后台开启
        AutoBackupCloudConfirmDialog(
            host = confirmingHost,
            reconfirm = confirming.status == AutoBackupCloudStatus.CONFIG_CHANGED,
            onConfirm = { runCloud(CloudOperation.ENABLE, confirming) },
            onDismiss = { cloudConfirm = null },
        )
    }
}

private enum class CloudOperation {
    CHECK,
    ENABLE,
    DISABLE,
}

@Composable
private fun AutoBackupCloudConfirmDialog(
    host: String,
    reconfirm: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        if (reconfirm) R.string.auto_backup_cloud_reconfirm_title else R.string.auto_backup_cloud_confirm_title
    val action =
        if (reconfirm) R.string.auto_backup_cloud_reconfirm_action else R.string.auto_backup_cloud_confirm_action
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.auto_backup_cloud_confirm_host, host),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.auto_backup_cloud_confirm_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.auto_backup_cloud_cancel)) }
        },
    )
}

@Composable
private fun AutoBackupCloudStatusText(
    loaded: Boolean,
    busy: Boolean,
    state: AutoBackupCloudState?,
    dateFormatter: DateFormat,
) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
    val enabled = state?.enabled == true
    val hostRes =
        if (enabled) {
            R.string.auto_backup_cloud_host_unavailable_enabled
        } else {
            R.string.auto_backup_cloud_host_unavailable
        }
    val waitingRes =
        if (enabled) R.string.auto_backup_cloud_status_waiting else R.string.auto_backup_cloud_status_off
    val text =
        when {
            !loaded -> stringResource(R.string.auto_backup_cloud_loading)
            busy -> stringResource(R.string.auto_backup_cloud_updating)
            state == null -> stringResource(R.string.auto_backup_cloud_state_unavailable)
            state.host == null -> stringResource(hostRes)
            state.status == AutoBackupCloudStatus.NONE -> stringResource(waitingRes)
            state.status == AutoBackupCloudStatus.RETRY_PENDING ->
                stringResource(R.string.auto_backup_cloud_status_retry_pending)
            state.status == AutoBackupCloudStatus.SUCCESS && state.timestamp > 0L ->
                stringResource(
                    R.string.auto_backup_cloud_status_success_time,
                    formatBackupTime(state.timestamp, dateFormatter),
                )
            state.status == AutoBackupCloudStatus.SUCCESS ->
                stringResource(R.string.auto_backup_cloud_status_success)
            state.status == AutoBackupCloudStatus.FAILED && state.timestamp > 0L ->
                stringResource(
                    R.string.auto_backup_cloud_status_failed_time,
                    formatBackupTime(state.timestamp, dateFormatter),
                )
            state.status == AutoBackupCloudStatus.FAILED ->
                stringResource(R.string.auto_backup_cloud_status_failed)
            else -> stringResource(R.string.auto_backup_cloud_status_config_changed)
        }
    val failed =
        state?.host == null && state?.enabled == true ||
            state?.status == AutoBackupCloudStatus.FAILED ||
            state?.status == AutoBackupCloudStatus.CONFIG_CHANGED
    val color =
        if (loaded && !busy && failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = modifier,
    )
}

@Composable
private fun AutoBackupLastStatus(
    loaded: Boolean,
    last: AutoBackupLastResult?,
    dateFormatter: DateFormat,
) {
    val textModifier =
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
    if (!loaded) {
        Text(
            text = stringResource(R.string.auto_backup_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = textModifier,
        )
        return
    }
    if (last == null) {
        Text(
            text = stringResource(R.string.auto_backup_last_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = textModifier,
        )
        return
    }
    val timeText = formatBackupTime(last.timeMs, dateFormatter)
    if (last.success) {
        Column(
            modifier = textModifier,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.auto_backup_last_success, timeText),
                style = MaterialTheme.typography.bodyLarge,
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
        }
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
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = textModifier,
        )
    }
}

private fun formatBackupTime(
    timeMs: Long,
    formatter: DateFormat,
): String = formatter.format(Date(timeMs))
