package com.crow.module_main.ui.compose.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.crow.base.application.networkHint
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_main.backup.AUTO_BACKUP_CLOUD_REMOTE_FILE
import com.crow.module_main.backup.BackupCodec
import com.crow.module_main.backup.BackupManager
import com.crow.module_main.backup.BackupSnapshot
import com.crow.module_main.backup.BackupTooLargeException
import com.crow.module_main.backup.ProgressConflictPolicy
import com.crow.module_main.backup.ProgressConflictPreview
import com.crow.module_main.backup.WebDavClient
import com.crow.module_main.backup.WebDavConfig
import com.crow.module_main.backup.WebDavHttpException
import com.crow.module_main.backup.WebDavMessageException
import com.crow.module_main.backup.WebDavPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.crow.base.R as UiR
import com.crow.module_main.R as MainR

/**
 * 本地配置与阅读记录的备份与恢复页。
 *
 * 本地导出/导入走系统 SAF 文件选择器，无需申请额外存储权限；
 * WebDAV 同步走独立 HTTP 客户端，恢复时统一弹确认窗让用户按需勾选恢复项。
 */
@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    onRestartApp: () -> Unit,
    embedded: Boolean = false,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val savedDav = remember { WebDavPrefs.load() }
    var serverUrl by remember { mutableStateOf(savedDav.serverUrl) }
    var username by remember { mutableStateOf(savedDav.username) }
    var password by remember { mutableStateOf(savedDav.password) }
    var remoteFileName by remember { mutableStateOf(savedDav.remoteFileName) }
    var passwordVisible by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupSnapshot?>(null) }
    var exportReport by remember { mutableStateOf<BackupExportOutcome?>(null) }
    var restorePrefs by remember { mutableStateOf(true) }
    var restoreHistory by remember { mutableStateOf(true) }
    var restorePointRefresh by remember { mutableStateOf(0) }

    fun currentDavConfig(): WebDavConfig =
        WebDavConfig(
            serverUrl = serverUrl,
            username = username,
            password = password,
            remoteFileName = remoteFileName,
        )

    fun davError(
        error: Throwable,
        fallback: Int,
    ): String =
        when (error) {
            is WebDavHttpException, is WebDavMessageException -> error.message.orEmpty()
            else -> error.networkHint() ?: context.getString(fallback)
        }

    fun saveDavForm(downloading: Boolean = false): WebDavConfig? {
        val cfg = currentDavConfig()
        val validation = WebDavClient.validateManualConfig(cfg, downloading)
        if (validation.isFailure) {
            val msg = davError(validation.exceptionOrNull()!!, UiR.string.base_ui_invalid)
            statusMessage = msg
            toast(msg)
            return null
        }
        // 恢复历史自动备份时不保存其保留名称，避免覆盖手动配置和自动授权。
        if (!downloading || !cfg.remoteFileName.equals(AUTO_BACKUP_CLOUD_REMOTE_FILE, ignoreCase = true)) {
            WebDavPrefs.save(cfg)
        }
        return cfg
    }

    val exportLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isBusy = true
                statusMessage = context.getString(UiR.string.base_ui_exporting)
                val outcome =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            // captureSnapshot 在同一 IO 协程内同步回调，普通可变列表即可
                            val omittedLines = mutableListOf<String>()
                            val snapshot =
                                BackupManager.captureSnapshot(appContext) { line ->
                                    omittedLines.add(line)
                                }
                            val encoded = BackupCodec.encode(snapshot)
                            val output =
                                appContext.contentResolver.openOutputStream(uri)
                                    ?: error(context.getString(UiR.string.base_ui_write_error))
                            output.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                            BackupExportOutcome(snapshot.chapters.size, omittedLines.toList())
                        }
                    }
                isBusy = false
                outcome
                    .onSuccess { result ->
                        if (result.omittedLines.isNotEmpty()) {
                            val summary =
                                context.getString(
                                    MainR.string.main_backup_partial_status,
                                    result.chapterCount,
                                    result.omittedLines.size,
                                )
                            statusMessage = summary
                            exportReport = result
                        } else {
                            val msg = context.getString(UiR.string.base_ui_exported, result.chapterCount)
                            statusMessage = msg
                            toast(msg)
                        }
                    }.onFailure { err ->
                        val msg =
                            if (err is BackupTooLargeException) {
                                context.getString(MainR.string.main_backup_too_large)
                            } else {
                                context.getString(
                                    UiR.string.base_ui_export_error,
                                    err.message ?: err.javaClass.simpleName,
                                )
                            }
                        statusMessage = msg
                        toast(msg)
                    }
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isBusy = true
                statusMessage = context.getString(UiR.string.base_ui_parsing)
                val outcome =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val input =
                                appContext.contentResolver.openInputStream(uri)
                                    ?: error(context.getString(UiR.string.base_ui_read_error))
                            val text = input.use { BackupCodec.readText(it) }
                            BackupCodec.decode(text).getOrThrow()
                        }
                    }
                isBusy = false
                outcome
                    .onSuccess { snapshot ->
                        statusMessage = null
                        restorePrefs = true
                        restoreHistory = true
                        pendingRestore = snapshot
                    }.onFailure { err ->
                        val msg =
                            if (err is BackupTooLargeException) {
                                context.getString(MainR.string.main_backup_too_large)
                            } else {
                                err.networkHint() ?: context.getString(UiR.string.base_ui_invalid)
                            }
                        statusMessage = msg
                        toast(msg)
                    }
            }
        }

    SettingPageScaffold(title = context.getString(UiR.string.base_ui_backup), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(context.getString(UiR.string.base_ui_local_json))
        SettingRow(
            title = context.getString(UiR.string.base_ui_export),
            description = context.getString(UiR.string.base_ui_export_hint),
            showArrow = false,
            onClick = {
                if (!isBusy) exportLauncher.launch(BackupManager.defaultBackupFileName())
            },
        )
        SettingRow(
            title = context.getString(UiR.string.base_ui_restore),
            description = context.getString(UiR.string.base_ui_restore_hint),
            showArrow = false,
            onClick = {
                if (!isBusy) importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
        )

        RestorePointRow(
            refreshToken = restorePointRefresh,
            enabled = !isBusy,
            onClick = {
                if (!isBusy) {
                    scope.launch {
                        if (isBusy) return@launch
                        isBusy = true
                        var loaded: BackupSnapshot? = null
                        var failed = false
                        try {
                            loaded =
                                withContext(Dispatchers.IO) {
                                    com.crow.module_main.backup
                                        .RestorePointStore(appContext)
                                        .read()
                                }
                        } catch (cancel: kotlinx.coroutines.CancellationException) {
                            throw cancel
                        } catch (_: Throwable) {
                            failed = true
                        } finally {
                            isBusy = false
                        }
                        if (loaded != null) {
                            restorePrefs = true
                            restoreHistory = true
                            pendingRestore = loaded
                        } else {
                            toast(
                                context.getString(
                                    if (failed) {
                                        MainR.string.restore_point_read_failed
                                    } else {
                                        MainR.string.restore_point_unavailable
                                    },
                                ),
                            )
                        }
                    }
                }
            },
        )
        AutoBackupSettings()
        SettingSectionTitle(context.getString(UiR.string.base_ui_dav))
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = SettingsCompactPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                enabled = !isBusy,
                singleLine = true,
                label = { Text(context.getString(UiR.string.base_ui_directory)) },
                placeholder = { Text("https://dav.jianguoyun.com/dav/CutmangaX/") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                enabled = !isBusy,
                singleLine = true,
                label = {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_user),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                enabled = !isBusy,
                singleLine = true,
                label = { Text(context.getString(UiR.string.base_ui_password)) },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription =
                                context.getString(
                                    if (passwordVisible) UiR.string.base_action_hide_password else UiR.string.base_action_show_password,
                                ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = remoteFileName,
                onValueChange = { remoteFileName = it },
                enabled = !isBusy,
                singleLine = true,
                label = { Text(context.getString(UiR.string.base_ui_filename)) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerLowest),
                )
            }

            // 按实际可用宽度和大字体缩放切换横排/纵排，避免两个按钮在窄屏上互相挤压。
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val stackedButtons = maxWidth < 320.dp || fontScale > 1.2f
                WebDavActionLayout(
                    stacked = stackedButtons,
                    testButton = { buttonModifier ->
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = click@{
                                val cfg = saveDavForm() ?: return@click
                                scope.launch {
                                    isBusy = true
                                    statusMessage = context.getString(UiR.string.base_ui_testing)
                                    val res = WebDavClient.testConnection(cfg)
                                    isBusy = false
                                    val msg =
                                        res.getOrElse {
                                            davError(it, UiR.string.base_ui_connect_error)
                                        }
                                    statusMessage = msg
                                    toast(msg)
                                }
                            },
                            modifier = buttonModifier,
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        com.crow.base.R.string.base_action_test_connection,
                                    ),
                            )
                        }
                    },
                    uploadButton = { buttonModifier ->
                        Button(
                            enabled = !isBusy,
                            onClick = click@{
                                val cfg = saveDavForm() ?: return@click
                                scope.launch {
                                    isBusy = true
                                    statusMessage = context.getString(UiR.string.base_ui_uploading)
                                    val prepared =
                                        withContext(Dispatchers.IO) {
                                            runCatching {
                                                // captureSnapshot 在同一 IO 协程内同步回调，普通可变列表即可
                                                val omittedLines = mutableListOf<String>()
                                                val snapshot =
                                                    BackupManager.captureSnapshot(appContext) { line ->
                                                        omittedLines.add(line)
                                                    }
                                                val json = BackupCodec.encode(snapshot)
                                                val exportOutcome =
                                                    BackupExportOutcome(snapshot.chapters.size, omittedLines.toList())
                                                json to exportOutcome
                                            }
                                        }
                                    val res =
                                        prepared.fold(
                                            onSuccess = { (json, result) ->
                                                WebDavClient.upload(cfg, json).map { msg -> msg to result }
                                            },
                                            onFailure = { Result.failure(it) },
                                        )
                                    isBusy = false
                                    res
                                        .onSuccess { (msg, result) ->
                                            if (result.omittedLines.isNotEmpty()) {
                                                val summary =
                                                    context.getString(
                                                        MainR.string.main_backup_partial_status,
                                                        result.chapterCount,
                                                        result.omittedLines.size,
                                                    )
                                                statusMessage = summary
                                                exportReport = result
                                            } else {
                                                statusMessage = msg
                                                toast(msg)
                                            }
                                        }.onFailure { err ->
                                            val msg =
                                                if (err is BackupTooLargeException) {
                                                    context.getString(MainR.string.main_backup_too_large)
                                                } else {
                                                    davError(err, UiR.string.base_ui_upload_error)
                                                }
                                            statusMessage = msg
                                            toast(msg)
                                        }
                                }
                            },
                            modifier = buttonModifier,
                        ) {
                            Text(text = stringResource(UiR.string.base_ui_upload))
                        }
                    },
                )
            }

            OutlinedButton(
                enabled = !isBusy,
                onClick = click@{
                    val cfg = saveDavForm(downloading = true) ?: return@click
                    scope.launch {
                        isBusy = true
                        statusMessage = context.getString(UiR.string.base_ui_downloading)
                        val decoded =
                            withContext(Dispatchers.IO) {
                                WebDavClient.download(cfg).fold(
                                    onSuccess = { downloaded ->
                                        runCatching { BackupCodec.decode(downloaded).getOrThrow() }
                                    },
                                    onFailure = { Result.failure(it) },
                                )
                            }
                        isBusy = false
                        decoded
                            .onSuccess { snapshot ->
                                statusMessage = null
                                restorePrefs = true
                                restoreHistory = true
                                pendingRestore = snapshot
                            }.onFailure { err ->
                                val msg =
                                    if (err is BackupTooLargeException) {
                                        context.getString(MainR.string.main_backup_too_large)
                                    } else {
                                        davError(err, UiR.string.base_ui_invalid)
                                    }
                                statusMessage = msg
                                toast(msg)
                            }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(context.getString(UiR.string.base_ui_restore_dav))
            }
        }
    }

    val snapshot = pendingRestore
    if (snapshot != null) {
        // 每次新预览都重置仅补缺选择，避免沿用上一次恢复策略。
        var policy by remember(snapshot) { mutableStateOf(ProgressConflictPolicy()) }
        var onlyMissing by remember(snapshot) { mutableStateOf(false) }
        var conflicts by remember(snapshot, restoreHistory) { mutableStateOf<ProgressConflictPreview?>(null) }
        var comparisonFailed by remember(snapshot, restoreHistory) { mutableStateOf(false) }
        LaunchedEffect(snapshot, restoreHistory) {
            policy = ProgressConflictPolicy()
            onlyMissing = false
            if (restoreHistory) {
                try {
                    conflicts = withContext(Dispatchers.IO) { BackupManager.progressConflicts(snapshot) }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    comparisonFailed = true
                }
            }
        }
        val exportTime =
            remember(snapshot.exportedAtMillis) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(snapshot.exportedAtMillis))
            }
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingRestore = null },
            title = {
                Text(
                    text = context.getString(UiR.string.base_ui_confirm),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                BackupRestorePreview(
                    snapshot = snapshot,
                    restorePrefs = restorePrefs,
                    restoreHistory = restoreHistory,
                    exportTime = exportTime,
                ) {
                    Spacer(Modifier.height(4.dp))
                    RestoreOptionRow(
                        label = context.getString(UiR.string.base_ui_prefs),
                        checked = restorePrefs,
                        enabled = !isBusy,
                        onCheckedChange = { restorePrefs = it },
                    )
                    RestoreOptionRow(
                        label = context.getString(MainR.string.restore_conflict_merge_records),
                        checked = restoreHistory,
                        enabled = !isBusy,
                        onCheckedChange = { restoreHistory = it },
                    )
                    // 仅补缺只影响阅读记录，关闭历史恢复时隐藏该选项与说明。
                    if (restoreHistory) {
                        RestoreOptionRow(
                            label = context.getString(MainR.string.restore_conflict_only_missing),
                            checked = onlyMissing,
                            enabled = !isBusy,
                            onCheckedChange = {
                                onlyMissing = it
                            },
                        )
                        val hintRes =
                            if (onlyMissing) {
                                MainR.string.restore_conflict_only_missing_hint
                            } else {
                                MainR.string.restore_conflict_merge_hint
                            }
                        Text(
                            text = context.getString(hintRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val current = conflicts
                        if (current != null) {
                            ProgressConflictControls(current, policy.copy(onlyMissing = onlyMissing), enabled = !isBusy) {
                                policy = it
                            }
                        } else {
                            Text(
                                context.getString(
                                    if (comparisonFailed) MainR.string.progress_conflict_failed else MainR.string.progress_conflict_loading,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isBusy && (restorePrefs || restoreHistory) && (!restoreHistory || conflicts != null),
                    onClick = {
                        val applyPrefs = restorePrefs
                        val applyHistory = restoreHistory
                        // 进入协程前捕获本次策略，防止等待期间界面切换改变实际恢复行为。
                        val applyPolicy = policy.copy(reviewedTimes = conflicts?.times, onlyMissing = onlyMissing)
                        if (!isBusy) {
                            scope.launch {
                                if (isBusy) return@launch
                                isBusy = true
                                val result =
                                    try {
                                        withContext(Dispatchers.IO) {
                                            BackupManager.restoreSnapshot(
                                                context = appContext,
                                                snapshot = snapshot,
                                                restorePrefs = applyPrefs,
                                                restoreHistory = applyHistory,
                                                conflictPolicy = applyPolicy,
                                            )
                                        }
                                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                                        isBusy = false
                                        restorePointRefresh += 1
                                        throw cancel
                                    } catch (error: Throwable) {
                                        isBusy = false
                                        restorePointRefresh += 1
                                        toast(context.getString(restorePointErrorResource(error)))
                                        return@launch
                                    }
                                isBusy = false
                                restorePointRefresh += 1
                                pendingRestore = null
                                val summary =
                                    buildList {
                                        if (result.appliedPrefs) add(context.getString(UiR.string.base_ui_restored))
                                        if (result.restoredFonts > 0) {
                                            add(context.getString(UiR.string.base_ui_restored_fonts, result.restoredFonts))
                                        }
                                        if (result.restoredBackground) {
                                            add(context.getString(UiR.string.base_ui_restored_background))
                                        }
                                        if (result.skippedAssets > 0) {
                                            add(context.getString(UiR.string.base_ui_restore_assets_skipped, result.skippedAssets))
                                        }
                                        if (applyHistory) {
                                            add(
                                                context.getString(
                                                    UiR.string.base_ui_merged,
                                                    result.mergedChapters,
                                                    result.mergedComicPages,
                                                    result.mergedNovelPositions,
                                                ),
                                            )
                                        }
                                    }.joinToString(" ")
                                statusMessage = summary
                                toast(summary)
                                if (result.appliedPrefs) {
                                    AppCompatDelegate.setDefaultNightMode(
                                        when (MangaXPreferencesConfig.mTheme) {
                                            MangaXThemeExt.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                                            MangaXThemeExt.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                                            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                                        },
                                    )
                                    onRestartApp()
                                }
                            }
                        }
                    },
                ) {
                    Text(context.getString(UiR.string.base_ui_restore_now))
                }
            },
            dismissButton = {
                TextButton(enabled = !isBusy, onClick = { pendingRestore = null }) {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_cancel),
                    )
                }
            },
        )
    }

    val report = exportReport
    if (report != null) {
        AlertDialog(
            onDismissRequest = { exportReport = null },
            title = {
                Text(
                    text = context.getString(MainR.string.main_backup_partial_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text =
                            context.getString(
                                MainR.string.main_backup_dialog_chapters,
                                report.chapterCount,
                            ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text =
                            context.getString(
                                MainR.string.main_backup_dialog_omitted,
                                report.omittedLines.size,
                            ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    report.omittedLines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { exportReport = null }) {
                    Text(context.getString(MainR.string.main_backup_dialog_confirm))
                }
            },
        )
    }
}

@Composable
private fun WebDavActionLayout(
    stacked: Boolean,
    testButton: @Composable (Modifier) -> Unit,
    uploadButton: @Composable (Modifier) -> Unit,
) {
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            testButton(Modifier.fillMaxWidth())
            uploadButton(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            testButton(Modifier.weight(1f))
            uploadButton(Modifier.weight(1f))
        }
    }
}

private data class BackupExportOutcome(
    val chapterCount: Int,
    val omittedLines: List<String>,
)

@Composable
private fun RestoreOptionRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    // 恢复选项文字显式跟随主题色，并在忙碌时与确认/取消按钮保持一致的禁用语义。
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SettingsRowMinHeight)
                .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color =
                if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}
