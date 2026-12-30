package com.crow.module_main.backup

import android.content.Context
import android.content.SharedPreferences
import com.crow.mangax.model.MangaXPreferencesConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

internal const val AUTO_BACKUP_CLOUD_REMOTE_FILE = "cutmangax-auto-backup.json"

internal enum class AutoBackupCloudStatus { NONE, SUCCESS, FAILED, CONFIG_CHANGED, RETRY_PENDING }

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
    private const val KEY_AUTH_EPOCH = "auth_epoch"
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
            if (!resolved.enabled) AutoBackupRetry.cancel(appContext)
        }
        val pending = AutoBackupRetry.hasPending(appContext)
        return when {
            resolved.enabled && pending -> resolved.copy(status = AutoBackupCloudStatus.RETRY_PENDING)
            resolved.status == AutoBackupCloudStatus.RETRY_PENDING && !pending ->
                resolved.copy(status = AutoBackupCloudStatus.NONE, timestamp = 0L)
            else -> resolved
        }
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
        return writeRecord(
            appContext,
            updated,
            java.util.UUID
                .randomUUID()
                .toString(),
        )
    }

    // 显式清除启用位、绑定与结果，避免残留状态在后续读取时被误判为有效授权。
    @Synchronized
    fun disable(context: Context) {
        AutoBackupRetry.cancel(context)
        runCatching {
            val appContext = context.applicationContext
            writeRecord(
                appContext,
                EMPTY_RECORD,
                java.util.UUID
                    .randomUUID()
                    .toString(),
            )
        }
    }

    @Synchronized
    fun localDisabled(context: Context) {
        AutoBackupRetry.cancel(context)
        val record = readRecord(context)
        val updated =
            if (record.status == AutoBackupCloudStatus.RETRY_PENDING) {
                record.copy(status = AutoBackupCloudStatus.NONE, timestamp = 0L)
            } else {
                record
            }
        writeRecord(
            context,
            updated,
            java.util.UUID
                .randomUUID()
                .toString(),
        )
    }

    @Synchronized
    fun enqueue(
        context: Context,
        name: String,
        binding: String?,
        digest: String,
    ) {
        if (binding == null || authorizedConfig(context, binding) == null) return
        when (AutoBackupRetry.enqueue(context, name, binding, digest)) {
            AutoBackupRetry.EnqueueResult.SCHEDULED -> updateStatus(context, binding, AutoBackupCloudStatus.RETRY_PENDING)
            AutoBackupRetry.EnqueueResult.FAILED -> updateStatus(context, binding, AutoBackupCloudStatus.FAILED)
            AutoBackupRetry.EnqueueResult.SUPERSEDED -> Unit
        }
    }

    @Synchronized
    fun authorization(context: Context): String? {
        val current = state(context)
        if (!current.enabled || !AutoBackupRepository.loadSettings(context).enabled) return null
        val epoch = prefs(context).getString(KEY_AUTH_EPOCH, null)
        return if (epoch == null) current.binding else "${current.binding}:$epoch"
    }

    @Synchronized
    fun authorizedConfig(
        context: Context,
        binding: String,
    ): WebDavConfig? {
        val current = authorization(context)
        if (!AutoBackupRetryPolicy.isAuthorized(binding, current, current != null)) return null
        return WebDavPrefs.load().copy(remoteFileName = AUTO_BACKUP_CLOUD_REMOTE_FILE)
    }

    @Synchronized
    fun updateStatus(
        context: Context,
        binding: String,
        status: AutoBackupCloudStatus,
    ) {
        if (authorizedConfig(context, binding) == null) return
        val record = readRecord(context)
        writeRecord(context, record.copy(status = status, timestamp = System.currentTimeMillis()))
    }

    @Synchronized
    fun complete(
        context: Context,
        token: String,
        binding: String,
        status: AutoBackupCloudStatus,
    ) {
        if (AutoBackupRetry.finish(context, token)) updateStatus(context, binding, status)
    }

    private fun loadEndpoint(): AutoBackupCloudEndpoint? {
        val config = WebDavPrefs.load()
        return resolveAutoBackupCloudEndpoint(
            rawUrl = config.serverUrl,
            username = config.username,
            manualFileName = config.remoteFileName,
            copyName = MangaXPreferencesConfig.mCopyName,
        )?.let {
            val configRevision = WebDavPrefs.revision()
            val accountRevision = MangaXPreferencesConfig.copyNameRevision()
            if (configRevision.isEmpty() && accountRevision.isEmpty()) {
                it
            } else {
                it.copy(binding = "${it.binding}:$configRevision:$accountRevision")
            }
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun observePreferences(context: Context): SharedPreferences = prefs(context)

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
        epoch: String? = null,
    ): Boolean =
        runCatching {
            prefs(context)
                .edit()
                .putBoolean(KEY_ENABLED, record.enabled)
                .putString(KEY_BINDING, record.binding)
                .putString(KEY_STATUS, record.status.name)
                .putLong(KEY_TIME_MS, record.timestamp)
                .apply { if (epoch != null) putString(KEY_AUTH_EPOCH, epoch) }
                .commit()
        }.getOrDefault(false)
}
