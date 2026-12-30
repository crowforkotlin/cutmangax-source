package com.crow.module_main.backup

import android.content.Context
import android.content.SharedPreferences
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

internal const val AUTO_BACKUP_CLOUD_REMOTE_FILE = "cutmangax-auto-backup.json"

internal enum class AutoBackupCloudStatus { NONE, SUCCESS, FAILED, CONFIG_CHANGED }

internal data class AutoBackupCloudState(
    val enabled: Boolean,
    val host: String?,
    val status: AutoBackupCloudStatus,
    val timestamp: Long,
    val binding: String,
)

internal data class AutoBackupCloudEndpoint(
    val host: String,
    val binding: String,
)

internal data class AutoBackupCloudRecord(
    val enabled: Boolean,
    val binding: String?,
    val status: AutoBackupCloudStatus,
    val timestamp: Long,
)

// 手动文件名参与指纹绑定；含 URL 歧义字符或与固定远端文件同名（忽略大小写）时整组配置不可用。
internal fun isUnambiguousManualFileName(fileName: String): Boolean {
    if (fileName.isEmpty() || fileName == "." || fileName == ".." || fileName != fileName.trim()) {
        return false
    }
    if (fileName.any { it in "%?#/\\" || it.isISOControl() }) return false
    return !fileName.equals(AUTO_BACKUP_CLOUD_REMOTE_FILE, ignoreCase = true)
}

// 复用已有规范化与 OkHttp 解析，不自行解析 URL；查询串和片段会造成远端目标歧义，直接拒绝。
internal fun resolveAutoBackupCloudEndpoint(
    rawUrl: String,
    username: String,
    manualFileName: String,
    copyName: String,
): AutoBackupCloudEndpoint? {
    if (!isUnambiguousManualFileName(manualFileName)) return null
    val normalized =
        runCatching {
            WebDavClient.normalizeDirectoryUrl(rawUrl).getOrNull()
        }.getOrNull() ?: return null
    val url = normalized.toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    if (url.query != null || url.fragment != null || url.host.isBlank()) return null
    val binding = autoBackupCloudFingerprint(url.toString(), username, manualFileName, copyName)
    return AutoBackupCloudEndpoint(url.host, binding)
}

// 长度前缀拼接后做 SHA-256，避免字段边界歧义；存储层只保留该指纹，不写入任何原始配置。
internal fun autoBackupCloudFingerprint(
    canonicalUrl: String,
    username: String,
    manualFileName: String,
    copyName: String,
): String {
    val digest = MessageDigest.getInstance("SHA-256")
    listOf(canonicalUrl, username, manualFileName, copyName).forEach { part ->
        val bytes = part.toByteArray(Charsets.UTF_8)
        digest.update(bytes.size.toString().toByteArray(Charsets.UTF_8))
        digest.update(':'.code.toByte())
        digest.update(bytes)
    }
    return digest.digest().joinToString("") { byte ->
        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}

// 纯状态推导，不写存储；绑定指纹变化会撤销有效授权并标记 CONFIG_CHANGED。
internal fun resolveAutoBackupCloudState(
    record: AutoBackupCloudRecord,
    endpoint: AutoBackupCloudEndpoint?,
): AutoBackupCloudState {
    val binding = endpoint?.binding.orEmpty()
    val changed = record.binding != null && record.binding != binding
    return AutoBackupCloudState(
        enabled = record.enabled && endpoint != null && record.binding == binding,
        host = endpoint?.host,
        status = if (changed) AutoBackupCloudStatus.CONFIG_CHANGED else record.status,
        timestamp = record.timestamp,
        binding = binding,
    )
}

internal object AutoBackupCloud {
    private const val PREFS_NAME = "auto_backup_cloud_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_BINDING = "binding"
    private const val KEY_STATUS = "status"
    private const val KEY_TIME_MS = "time_ms"
    private val EMPTY_RECORD = AutoBackupCloudRecord(false, null, AutoBackupCloudStatus.NONE, 0L)

    // 状态读取与失效落盘共用对象锁，避免并发关闭或换绑时读到过期记录后回写旧值。
    @Synchronized
    fun state(context: Context): AutoBackupCloudState {
        val appContext = context.applicationContext
        val record = readRecord(appContext)
        val endpointResult = runCatching { loadEndpoint() }
        val resolved = resolveAutoBackupCloudState(record, endpointResult.getOrNull())
        val changed = record.binding != null && record.binding != resolved.binding
        val invalidate =
            record.enabled != resolved.enabled || (changed && record.status != resolved.status)
        if (endpointResult.isSuccess && invalidate) {
            // 立即落盘撤销授权，避免改回旧配置后自动恢复启用。
            writeRecord(appContext, record.copy(enabled = resolved.enabled, status = resolved.status))
        }
        return resolved
    }

    // 启用以当前状态为前置条件，锁内完成校验与写入，防止与关闭或换绑交错。
    @Synchronized
    fun enable(
        context: Context,
        expected: AutoBackupCloudState,
    ): Boolean {
        val appContext = context.applicationContext
        val current = state(appContext)
        if (current != expected || current.host == null || current.binding.isEmpty()) return false
        if (current.enabled) return true
        val previous = readRecord(appContext)
        val preserve =
            previous.binding == current.binding &&
                previous.status != AutoBackupCloudStatus.CONFIG_CHANGED
        val updated =
            previous.copy(
                enabled = true,
                binding = current.binding,
                status = if (preserve) previous.status else AutoBackupCloudStatus.NONE,
                timestamp = if (preserve) previous.timestamp else 0L,
            )
        return writeRecord(appContext, updated)
    }

    // 显式清除启用位、绑定与结果，避免残留状态在后续读取时被误判为有效授权。
    @Synchronized
    fun disable(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val record = readRecord(appContext)
            if (record != EMPTY_RECORD) writeRecord(appContext, EMPTY_RECORD)
        }
    }

    // 定时任务在启动前记录的授权指纹传入此处，避免任务执行期间新启用或换配置后仍然上传。
    // 此入口不持锁，联网过程不得处于对象锁内。
    fun uploadAfterLocalSuccess(
        context: Context,
        jsonContent: String,
        cancellation: AutoBackupCancellation,
        authorizedBinding: String?,
    ) {
        // 云端失败、配置读取异常都在此吸收，不能影响已完成的本地备份结果。
        runCatching { tryUpload(context, jsonContent, cancellation, authorizedBinding) }
    }

    private fun tryUpload(
        context: Context,
        jsonContent: String,
        cancellation: AutoBackupCancellation,
        authorizedBinding: String?,
    ) {
        if (authorizedBinding.isNullOrEmpty() || cancellation.isCancelled()) return
        val appContext = context.applicationContext
        if (!AutoBackupRepository.loadSettings(appContext).enabled) return
        val config = WebDavPrefs.load()
        val endpoint =
            resolveAutoBackupCloudEndpoint(
                rawUrl = config.serverUrl,
                username = config.username,
                manualFileName = config.remoteFileName,
                copyName = MangaXPreferencesConfig.mCopyName,
            ) ?: return
        if (endpoint.binding != authorizedBinding) return
        if (!isUploadAuthorized(appContext, authorizedBinding, cancellation)) return
        // 仅覆盖固定独立文件，直接复用原始 JSON；此调用位于本地备份锁之外的后台线程。
        val targetConfig = config.copy(remoteFileName = AUTO_BACKUP_CLOUD_REMOTE_FILE)
        val uploaded =
            runCatching {
                runBlocking { WebDavClient.upload(targetConfig, jsonContent) }
            }.getOrNull()?.isSuccess == true
        updateUploadResult(appContext, authorizedBinding, cancellation, uploaded)
    }

    // 联网前后仅在短临界区内复核授权，读取当前状态与记录，避免锁覆盖网络等待。
    @Synchronized
    private fun isUploadAuthorized(
        appContext: Context,
        authorizedBinding: String,
        cancellation: AutoBackupCancellation,
    ): Boolean {
        if (cancellation.isCancelled()) return false
        val current = state(appContext)
        if (!current.enabled || current.binding != authorizedBinding) return false
        val record = readRecord(appContext)
        return record.enabled &&
            record.binding == authorizedBinding &&
            !cancellation.isCancelled()
    }

    // 网络返回后独立在对象锁内复核授权仍启用、绑定一致且未取消，只更新结果状态与时间。
    @Synchronized
    private fun updateUploadResult(
        appContext: Context,
        authorizedBinding: String,
        cancellation: AutoBackupCancellation,
        uploaded: Boolean,
    ) {
        if (!isUploadAuthorized(appContext, authorizedBinding, cancellation)) return
        val record = readRecord(appContext)
        writeRecord(
            appContext,
            record.copy(
                status = if (uploaded) AutoBackupCloudStatus.SUCCESS else AutoBackupCloudStatus.FAILED,
                timestamp = System.currentTimeMillis(),
            ),
        )
    }

    private fun loadEndpoint(): AutoBackupCloudEndpoint? {
        val config = WebDavPrefs.load()
        return resolveAutoBackupCloudEndpoint(
            rawUrl = config.serverUrl,
            username = config.username,
            manualFileName = config.remoteFileName,
            copyName = MangaXPreferencesConfig.mCopyName,
        )
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readRecord(context: Context): AutoBackupCloudRecord =
        runCatching {
            val preferences = prefs(context)
            val status =
                runCatching {
                    AutoBackupCloudStatus.valueOf(preferences.getString(KEY_STATUS, null).orEmpty())
                }.getOrDefault(AutoBackupCloudStatus.NONE)
            AutoBackupCloudRecord(
                preferences.getBoolean(KEY_ENABLED, false),
                preferences.getString(KEY_BINDING, null),
                status,
                preferences.getLong(KEY_TIME_MS, 0L),
            )
        }.getOrDefault(EMPTY_RECORD)

    private fun writeRecord(
        context: Context,
        record: AutoBackupCloudRecord,
    ): Boolean =
        runCatching {
            prefs(context)
                .edit()
                .putBoolean(KEY_ENABLED, record.enabled)
                .putString(KEY_BINDING, record.binding)
                .putString(KEY_STATUS, record.status.name)
                .putLong(KEY_TIME_MS, record.timestamp)
                .commit()
        }.getOrDefault(false)
}
