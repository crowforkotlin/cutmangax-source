package com.crow.module_main.backup

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// 自动备份的纯策略逻辑：不依赖 Android 上下文，便于 JVM 单测覆盖保留与命名规则。
object AutoBackupPolicy {
    val INTERVAL_DAY_OPTIONS = listOf(1, 3, 7)
    val RETENTION_OPTIONS = listOf(1, 3, 5, 10)
    const val DEFAULT_INTERVAL_DAYS = 3
    const val DEFAULT_RETENTION_COUNT = 3
    const val BACKUP_DIR_NAME = "auto_backup"
    const val BACKUP_FILE_PREFIX = "auto-backup-"
    const val BACKUP_FILE_SUFFIX = ".json"
    const val TEMP_FILE_PREFIX = ".auto-backup-"
    const val TEMP_FILE_SUFFIX = ".tmp"

    // 严格自有命名：仅匹配本功能生成的时间戳备份，避免清理时误删用户或旧版本文件。
    private val BACKUP_NAME_REGEX =
        Regex("""^auto-backup-\d{8}-\d{6}-\d{3}(?:-\d+)?\.json$""")
    private val TEMP_NAME_REGEX =
        Regex("""^\.auto-backup-\d{8}-\d{6}-\d{3}(?:-\d+)?\.tmp$""")

    fun normalizeIntervalDays(value: Int): Int = if (value in INTERVAL_DAY_OPTIONS) value else DEFAULT_INTERVAL_DAYS

    fun normalizeRetentionCount(value: Int): Int = if (value in RETENTION_OPTIONS) value else DEFAULT_RETENTION_COUNT

    fun intervalMillis(days: Int): Long = normalizeIntervalDays(days).toLong() * 24L * 60L * 60L * 1000L

    fun isOwnBackupFileName(name: String): Boolean = BACKUP_NAME_REGEX.matches(name)

    fun isOwnTempFileName(name: String): Boolean = TEMP_NAME_REGEX.matches(name)

    // 清理只返回超出保留份数的自有备份名；受保护的新备份即使时钟回拨也会被保留。
    fun staleBackups(
        names: Collection<String>,
        keep: Int,
        protect: String? = null,
    ): List<String> {
        val keepCount = normalizeRetentionCount(keep)
        val ownNames = names.filter { isOwnBackupFileName(it) }.distinct().sortedDescending()
        val retained = LinkedHashSet<String>()
        if (protect != null && protect in ownNames) {
            retained.add(protect)
        }
        for (name in ownNames) {
            if (retained.size >= keepCount) {
                break
            }
            retained.add(name)
        }
        return ownNames.filterNot(retained::contains).sorted()
    }

    // 文件名使用 UTC 固定宽度时间戳，字符串倒序即时间倒序，重启后也无需额外索引。
    fun backupFileName(
        timeMs: Long,
        existingNames: Set<String> = emptySet(),
    ): String {
        val base = "$BACKUP_FILE_PREFIX${formatTimestamp(timeMs)}"
        return uniqueName(base, BACKUP_FILE_SUFFIX, existingNames)
    }

    fun tempFileName(
        timeMs: Long,
        existingNames: Set<String> = emptySet(),
    ): String {
        val base = "$TEMP_FILE_PREFIX${formatTimestamp(timeMs)}"
        return uniqueName(base, TEMP_FILE_SUFFIX, existingNames)
    }

    private fun formatTimestamp(timeMs: Long): String {
        val formatter = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date(timeMs))
    }

    private fun uniqueName(
        base: String,
        suffix: String,
        existingNames: Set<String>,
    ): String {
        var candidate = "$base$suffix"
        var index = 1
        while (candidate in existingNames) {
            candidate = "$base-$index$suffix"
            index += 1
        }
        return candidate
    }
}
