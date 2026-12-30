package com.crow.module_main.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.locks.ReentrantLock

data class AutoBackupSettings(
    val enabled: Boolean = false,
    val intervalDays: Int = AutoBackupPolicy.DEFAULT_INTERVAL_DAYS,
    val retentionCount: Int = AutoBackupPolicy.DEFAULT_RETENTION_COUNT,
    val introAcknowledged: Boolean = false,
)

data class AutoBackupFile(
    val name: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
)

data class AutoBackupLastResult(
    val success: Boolean,
    val timeMs: Long,
    val errorMessage: String? = null,
    val omittedFonts: Int = 0,
    val omittedBackground: Boolean = false,
)

data class AutoBackupUiState(
    val settings: AutoBackupSettings = AutoBackupSettings(),
    val lastResult: AutoBackupLastResult? = null,
    val backups: List<AutoBackupFile> = emptyList(),
)

sealed class AutoBackupRunResult {
    data class Success(
        val fileName: String,
        val omittedFonts: Int,
        val omittedBackground: Boolean,
        val deletedOldCount: Int,
    ) : AutoBackupRunResult()

    data class Failure(
        val message: String,
    ) : AutoBackupRunResult()

    object Cancelled : AutoBackupRunResult()
}

sealed class AutoBackupExportResult {
    object Success : AutoBackupExportResult()

    data class Failure(
        val message: String,
    ) : AutoBackupExportResult()
}

class AutoBackupCancellation {
    @Volatile
    private var cancelled = false

    private var call: okhttp3.Call? = null

    @Synchronized
    fun attach(value: okhttp3.Call): Boolean {
        if (cancelled) return false
        call = value
        return true
    }

    @Synchronized
    fun detach(value: okhttp3.Call) {
        if (call === value) call = null
    }

    @Synchronized
    fun cancel() {
        cancelled = true
        call?.cancel()
    }

    fun isCancelled(): Boolean = cancelled
}

object AutoBackupRepository {
    private const val PREFS_NAME = "auto_backup_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_INTERVAL_DAYS = "interval_days"
    private const val KEY_RETENTION_COUNT = "retention_count"
    private const val KEY_INTRO_ACKNOWLEDGED = "intro_acknowledged"
    private const val KEY_LAST_TIME_MS = "last_time_ms"
    private const val KEY_LAST_SUCCESS = "last_success"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_LAST_OMITTED_FONTS = "last_omitted_fonts"
    private const val KEY_LAST_OMITTED_BACKGROUND = "last_omitted_background"

    // 进程内互斥锁串行化备份写入、旧文件清理与导出读取，避免并发清理正在导出的文件。
    private val ioLock = ReentrantLock()

    @Synchronized
    fun setEnabled(
        context: Context,
        enabled: Boolean,
        acknowledgeIntro: Boolean,
    ): Boolean {
        val appContext = context.applicationContext
        val current = loadSettings(appContext)
        val updated =
            current.copy(
                enabled = enabled,
                introAcknowledged = current.introAcknowledged || acknowledgeIntro,
            )
        if (!enabled) {
            // 先落盘禁用再取消任务，任务执行前也会再次校验开关，避免停用后仍产生备份。
            saveSettings(appContext, updated)
            AutoBackupScheduler.cancel(appContext)
            AutoBackupCloud.localDisabled(appContext)
            return true
        }
        // 先持久化再调度；调度失败则回滚，避免界面显示已启用但没有周期任务。
        saveSettings(appContext, updated)
        if (!AutoBackupScheduler.schedule(appContext, updated.intervalDays)) {
            saveSettings(appContext, current)
            return false
        }
        return true
    }

    @Synchronized
    fun setIntervalDays(
        context: Context,
        days: Int,
    ): Boolean {
        val appContext = context.applicationContext
        val current = loadSettings(appContext)
        val updated = current.copy(intervalDays = AutoBackupPolicy.normalizeIntervalDays(days))
        if (updated == current) {
            return true
        }
        saveSettings(appContext, updated)
        if (updated.enabled && !AutoBackupScheduler.schedule(appContext, updated.intervalDays)) {
            saveSettings(appContext, current)
            return false
        }
        return true
    }

    @Synchronized
    fun setRetentionCount(
        context: Context,
        count: Int,
    ) {
        val appContext = context.applicationContext
        val current = loadSettings(appContext)
        val updated =
            current.copy(
                retentionCount = AutoBackupPolicy.normalizeRetentionCount(count),
            )
        if (updated != current) {
            // 保留份数只影响下一次成功备份后的清理，不在设置变更时提前删除旧备份。
            saveSettings(appContext, updated)
        }
    }

    @Synchronized
    fun reconcile(context: Context) {
        val appContext = context.applicationContext
        AutoBackupScheduler.reconcile(appContext, loadSettings(appContext))
        AutoBackupRetry.reconcile(appContext)
    }

    fun loadSettings(context: Context): AutoBackupSettings {
        val preferences = prefs(context)
        val intervalDays =
            preferences.getInt(
                KEY_INTERVAL_DAYS,
                AutoBackupPolicy.DEFAULT_INTERVAL_DAYS,
            )
        val retentionCount =
            preferences.getInt(
                KEY_RETENTION_COUNT,
                AutoBackupPolicy.DEFAULT_RETENTION_COUNT,
            )
        val settings =
            AutoBackupSettings(
                enabled = preferences.getBoolean(KEY_ENABLED, false),
                intervalDays = AutoBackupPolicy.normalizeIntervalDays(intervalDays),
                retentionCount = AutoBackupPolicy.normalizeRetentionCount(retentionCount),
                introAcknowledged = preferences.getBoolean(KEY_INTRO_ACKNOWLEDGED, false),
            )
        return settings
    }

    fun loadUiState(context: Context): AutoBackupUiState {
        val appContext = context.applicationContext
        val state =
            AutoBackupUiState(
                settings = loadSettings(appContext),
                lastResult = loadLastResult(appContext),
                backups = listBackups(appContext),
            )
        return state
    }

    fun performBackup(
        context: Context,
        cancellation: AutoBackupCancellation = AutoBackupCancellation(),
        nowMs: Long = System.currentTimeMillis(),
        cloudBinding: String? = null,
    ): AutoBackupRunResult = performBackupLocked(context.applicationContext, cancellation, nowMs, cloudBinding)

    private fun performBackupLocked(
        appContext: Context,
        cancellation: AutoBackupCancellation,
        nowMs: Long,
        cloudBinding: String?,
    ): AutoBackupRunResult {
        try {
            ioLock.lockInterruptibly()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return AutoBackupRunResult.Cancelled
        }
        var tempFile: File? = null
        try {
            if (cancellation.isCancelled()) {
                return AutoBackupRunResult.Cancelled
            }
            val dir = backupDir(appContext)
            if (!dir.exists() && !dir.mkdirs()) {
                val error = IOException("Cannot create backup directory")
                return fail(appContext, nowMs, error)
            }
            if (!dir.isDirectory) {
                val error = IOException("Backup path is not a directory")
                return fail(appContext, nowMs, error)
            }
            val snapshot =
                try {
                    BackupManager.captureSnapshot(appContext)
                } catch (e: Exception) {
                    return fail(appContext, nowMs, e)
                }
            if (cancellation.isCancelled()) {
                return AutoBackupRunResult.Cancelled
            }
            val encoded =
                try {
                    BackupCodec.encode(snapshot)
                } catch (e: Exception) {
                    return fail(appContext, nowMs, e)
                }
            if (cancellation.isCancelled()) {
                return AutoBackupRunResult.Cancelled
            }
            val existingNames = dir.list()?.toSet() ?: emptySet()
            val fileName = AutoBackupPolicy.backupFileName(nowMs, existingNames)
            val tempName = AutoBackupPolicy.tempFileName(nowMs, existingNames)
            val target = File(dir, fileName)
            val temp = File(dir, tempName)
            tempFile = temp
            val bytes = encoded.toByteArray(Charsets.UTF_8)
            try {
                FileOutputStream(temp).use { output ->
                    output.write(bytes)
                    output.flush()
                    output.fd.sync()
                }
            } catch (e: Exception) {
                return fail(appContext, nowMs, e)
            }
            if (cancellation.isCancelled()) {
                return AutoBackupRunResult.Cancelled
            }
            try {
                // 同目录临时文件写完后用 POSIX rename 原子改名，成功前旧备份不受影响。
                Os.rename(temp.absolutePath, target.absolutePath)
            } catch (e: Exception) {
                return fail(appContext, nowMs, e)
            }
            tempFile = null
            val deletedOldCount =
                runCatching {
                    cleanupOldBackups(appContext, dir, fileName)
                }.getOrDefault(0)
            val omittedFonts = snapshot.omittedFonts
            val omittedBackground = snapshot.omittedBackground
            recordSuccess(appContext, nowMs, omittedFonts, omittedBackground)
            if (cloudBinding != null && omittedFonts == 0 && !omittedBackground) {
                // 云端调度失败不能影响已完成的本地备份。
                runCatching {
                    AutoBackupCloud.enqueue(appContext, fileName, cloudBinding, AutoBackupRetryPolicy.digest(bytes))
                }
            }
            return AutoBackupRunResult.Success(
                fileName = fileName,
                omittedFonts = omittedFonts,
                omittedBackground = omittedBackground,
                deletedOldCount = deletedOldCount,
            )
        } finally {
            tempFile?.let { file ->
                runCatching {
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }
            ioLock.unlock()
        }
    }

    fun exportBackup(
        context: Context,
        fileName: String,
        target: Uri,
    ): AutoBackupExportResult {
        if (!AutoBackupPolicy.isOwnBackupFileName(fileName)) {
            return AutoBackupExportResult.Failure("Invalid backup name")
        }
        val appContext = context.applicationContext
        try {
            ioLock.lockInterruptibly()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return AutoBackupExportResult.Failure("Interrupted")
        }
        try {
            val source = File(backupDir(appContext), fileName)
            if (!source.isFile) {
                return AutoBackupExportResult.Failure("Backup not found")
            }
            val output = appContext.contentResolver.openOutputStream(target, "w")
            if (output == null) {
                return AutoBackupExportResult.Failure("Cannot open destination")
            }
            output.use { stream ->
                source.inputStream().use { input ->
                    input.copyTo(stream)
                }
                stream.flush()
            }
            return AutoBackupExportResult.Success
        } catch (e: Exception) {
            val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            return AutoBackupExportResult.Failure(message)
        } finally {
            ioLock.unlock()
        }
    }

    // 备份目录固定在应用私有 noBackupFilesDir 子目录，卸载应用会随私有数据清除。
    private fun backupDir(context: Context): File = File(context.applicationContext.noBackupFilesDir, AutoBackupPolicy.BACKUP_DIR_NAME)

    internal fun readManagedBackup(
        context: Context,
        name: String,
        digest: String,
    ): ByteArray? {
        if (!AutoBackupPolicy.isOwnBackupFileName(name)) return null
        return runCatching {
            val root = context.applicationContext.noBackupFilesDir.canonicalFile
            val dir = File(root, AutoBackupPolicy.BACKUP_DIR_NAME)
            val file = File(dir, name)
            if (dir.canonicalFile != dir.absoluteFile || file.canonicalFile != file.absoluteFile) return null
            if (file.canonicalFile.parentFile != dir.canonicalFile || !file.isFile) return null
            val size = file.length()
            if (!AutoBackupRetryPolicy.validSize(size)) return null
            val content = ByteArray(size.toInt())
            java.io.DataInputStream(file.inputStream()).use {
                it.readFully(content)
                if (it.read() != -1) return null
            }
            content.takeIf { AutoBackupRetryPolicy.matches(it, digest) }
        }.getOrNull()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun saveSettings(
        context: Context,
        settings: AutoBackupSettings,
    ) {
        prefs(context)
            .edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putInt(KEY_INTERVAL_DAYS, settings.intervalDays)
            .putInt(KEY_RETENTION_COUNT, settings.retentionCount)
            .putBoolean(KEY_INTRO_ACKNOWLEDGED, settings.introAcknowledged)
            .commit()
    }

    private fun loadLastResult(context: Context): AutoBackupLastResult? {
        val preferences = prefs(context)
        if (!preferences.contains(KEY_LAST_TIME_MS)) {
            return null
        }
        val result =
            AutoBackupLastResult(
                success = preferences.getBoolean(KEY_LAST_SUCCESS, false),
                timeMs = preferences.getLong(KEY_LAST_TIME_MS, 0L),
                errorMessage = preferences.getString(KEY_LAST_ERROR, null),
                omittedFonts = preferences.getInt(KEY_LAST_OMITTED_FONTS, 0).coerceAtLeast(0),
                omittedBackground = preferences.getBoolean(KEY_LAST_OMITTED_BACKGROUND, false),
            )
        return result
    }

    private fun listBackups(context: Context): List<AutoBackupFile> {
        val files = backupDir(context).listFiles() ?: return emptyList()
        return files
            .asSequence()
            .filter { it.isFile && AutoBackupPolicy.isOwnBackupFileName(it.name) }
            .map { AutoBackupFile(it.name, it.lastModified(), it.length()) }
            .sortedByDescending { it.name }
            .toList()
    }

    // 只有新备份原子改名成功后才调用；只删除严格匹配自有命名的旧文件。
    private fun cleanupOldBackups(
        context: Context,
        dir: File,
        protectedFileName: String,
    ): Int {
        val names = dir.list()?.toList() ?: return 0
        val toDelete =
            AutoBackupPolicy.staleBackups(
                names = names,
                keep = loadSettings(context).retentionCount,
                protect = protectedFileName,
            )
        var deleted = 0
        for (name in toDelete) {
            if (!AutoBackupPolicy.isOwnBackupFileName(name)) {
                continue
            }
            val file = File(dir, name)
            if (file.isFile && file.name == name && file.delete()) {
                deleted += 1
            }
        }
        return deleted
    }

    private fun fail(
        context: Context,
        timeMs: Long,
        e: Exception,
    ): AutoBackupRunResult.Failure {
        val rawMessage = e.message
        val message =
            if (rawMessage.isNullOrBlank()) {
                e.javaClass.simpleName.ifBlank { "Unknown error" }
            } else {
                rawMessage
            }
        prefs(context)
            .edit()
            .putBoolean(KEY_LAST_SUCCESS, false)
            .putLong(KEY_LAST_TIME_MS, timeMs)
            .putString(KEY_LAST_ERROR, message)
            .putInt(KEY_LAST_OMITTED_FONTS, 0)
            .putBoolean(KEY_LAST_OMITTED_BACKGROUND, false)
            .commit()
        return AutoBackupRunResult.Failure(message)
    }

    private fun recordSuccess(
        context: Context,
        timeMs: Long,
        fonts: Int,
        background: Boolean,
    ) {
        prefs(context)
            .edit()
            .putBoolean(KEY_LAST_SUCCESS, true)
            .putLong(KEY_LAST_TIME_MS, timeMs)
            .remove(KEY_LAST_ERROR)
            .putInt(KEY_LAST_OMITTED_FONTS, fonts)
            .putBoolean(KEY_LAST_OMITTED_BACKGROUND, background)
            .commit()
    }
}
