package com.crow.mangax.tools

import android.content.Context
import coil3.imageLoader
import com.crow.base.tools.extensions.baseMMKV
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.locks.ReentrantLock

private const val BYTES_PER_MB = 1024L * 1024L
private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

/**
 * 图片磁盘缓存自动清理策略。
 *
 * 自动清理仅在冷启动时按容量阈值或周期触发，复用内置磁盘缓存（不改缓存目录、
 * 不直接删文件，也不清内存缓存）；默认关闭，未启用时不会初始化图片加载器。
 */
object ImageCacheCleanup {
    const val OFF = 0

    /** 与界面选项顺序一致：关闭、64 MB、128 MB、256 MB。 */
    val THRESHOLD_MB_OPTIONS: List<Int> = listOf(OFF, 64, 128, 256)

    /** 与界面选项顺序一致：关闭、7 天、14 天、30 天。 */
    val PERIOD_DAYS_OPTIONS: List<Int> = listOf(OFF, 7, 14, 30)

    private const val KEY_THRESHOLD_MB = "image_cache_cleanup_threshold_mb"
    private const val KEY_PERIOD_DAYS = "image_cache_cleanup_period_days"
    private const val KEY_LAST_CLEAN_AT = "image_cache_cleanup_last_clean_at"

    // cleanupLock 只串行化耗时的磁盘清理；主线程设置从不等待它。
    private val cleanupLock = ReentrantLock()

    // stateLock 仅保护轻量配置与周期基准读写，避免设置和清理互相覆盖。
    private val stateLock = Any()
    private var settingsVersion = 0L

    fun thresholdMb(): Int = synchronized(stateLock) { readThresholdLocked() }

    fun periodDays(): Int = synchronized(stateLock) { readPeriodDaysLocked() }

    fun setThresholdMb(value: Int) {
        val safe = sanitizeThresholdMb(value)
        // 主线程只做轻量配置写入，不进入 cleanupLock，避免等待正在清缓存的线程。
        synchronized(stateLock) {
            baseMMKV.encode(KEY_THRESHOLD_MB, safe)
            settingsVersion += 1
        }
    }

    fun setPeriodDays(value: Int) {
        val safe = sanitizePeriodDays(value)
        val anchor = if (safe == OFF) null else cycleAnchor(System.currentTimeMillis())
        // 选择有效周期即从当地当日零点重新计时；主线程同样不等待缓存清理锁。
        synchronized(stateLock) {
            if (anchor != null) {
                baseMMKV.encode(KEY_LAST_CLEAN_AT, anchor)
            }
            baseMMKV.encode(KEY_PERIOD_DAYS, safe)
            settingsVersion += 1
        }
    }

    /** 手动清理磁盘和内存缓存，调用方需在 IO 线程执行；成功后才重置周期基准。 */
    fun clearManually(context: Context): Boolean {
        cleanupLock.lock()
        try {
            val cleared =
                try {
                    // 仅手动清理同时清内存缓存；任一步异常都按失败处理。
                    context.imageLoader.diskCache?.clear()
                    context.imageLoader.memoryCache?.clear()
                    true
                } catch (e: Exception) {
                    false
                }
            if (!cleared) return false
            recordCleanupSuccess()
            return true
        } finally {
            cleanupLock.unlock()
        }
    }

    /**
     * 冷启动检查，调用方需在 IO 线程执行；每个进程只调用一次，不创建定时器或服务。
     * 未开启时直接返回，不初始化图片加载器，也不读取磁盘缓存；自动清理只清磁盘缓存。
     *
     * @return 仅在本次实际成功清空磁盘缓存后返回 true
     */
    fun onColdStart(context: Context): Boolean {
        val enabled =
            synchronized(stateLock) {
                isEnabled(readThresholdLocked(), readPeriodDaysLocked())
            }
        if (!enabled) return false

        cleanupLock.lock()
        try {
            val threshold: Int
            val period: Int
            val version: Long
            val nowMillis: Long
            val lastCleanMillis: Long
            synchronized(stateLock) {
                threshold = readThresholdLocked()
                period = readPeriodDaysLocked()
                if (!isEnabled(threshold, period)) return false
                version = settingsVersion
                nowMillis = System.currentTimeMillis()
                lastCleanMillis = readLastCleanLocked()
            }

            val periodDue = isPeriodDue(nowMillis, lastCleanMillis, period)
            // 周期已到期时无需读取体积；容量阈值关闭时也短路，避免多余访问磁盘缓存。
            val thresholdReached =
                !periodDue &&
                    threshold > OFF &&
                    isSizeReached(readDiskCacheBytes(context), threshold)
            if (!periodDue && !thresholdReached) {
                if (period != OFF && lastCleanMillis <= 0L) {
                    // 缺少周期基准属于异常配置：只补记当日起点，不把它误判为立即到期。
                    synchronized(stateLock) {
                        if (settingsVersion == version) {
                            baseMMKV.encode(KEY_LAST_CLEAN_AT, cycleAnchor(nowMillis))
                        }
                    }
                }
                return false
            }

            // 设置已变更则放弃旧决策，避免刚关闭开关仍按旧快照清空。
            val stillCurrent =
                synchronized(stateLock) {
                    settingsVersion == version &&
                        readThresholdLocked() == threshold &&
                        readPeriodDaysLocked() == period
                }
            if (!stillCurrent) return false
            if (!clearDiskCache(context)) return false
            recordCleanupSuccess()
            return true
        } finally {
            cleanupLock.unlock()
        }
    }

    private fun recordCleanupSuccess() {
        synchronized(stateLock) {
            // 成功清理后从当天零点重新计时，配置读写由 stateLock 串行化。
            baseMMKV.encode(KEY_LAST_CLEAN_AT, cycleAnchor(System.currentTimeMillis()))
        }
    }

    private fun readDiskCacheBytes(context: Context): Long =
        try {
            context.imageLoader.diskCache?.size ?: 0L
        } catch (e: Exception) {
            0L
        }

    private fun clearDiskCache(context: Context): Boolean =
        try {
            // 自动清理只清内置磁盘缓存，不改目录、不直接删文件、不动内存缓存。
            context.imageLoader.diskCache?.clear()
            true
        } catch (e: Exception) {
            // 失败时不返回成功，调用方不会写入清理成功时间。
            false
        }

    private fun readThresholdLocked(): Int =
        sanitizeThresholdMb(
            runCatching { baseMMKV.decodeInt(KEY_THRESHOLD_MB, OFF) }.getOrDefault(OFF),
        )

    private fun readPeriodDaysLocked(): Int =
        sanitizePeriodDays(
            runCatching { baseMMKV.decodeInt(KEY_PERIOD_DAYS, OFF) }.getOrDefault(OFF),
        )

    private fun readLastCleanLocked(): Long = runCatching { baseMMKV.decodeLong(KEY_LAST_CLEAN_AT, 0L) }.getOrDefault(0L)
}

internal fun sanitizeThresholdMb(value: Int): Int = if (value in ImageCacheCleanup.THRESHOLD_MB_OPTIONS) value else ImageCacheCleanup.OFF

internal fun sanitizePeriodDays(value: Int): Int = if (value in ImageCacheCleanup.PERIOD_DAYS_OPTIONS) value else ImageCacheCleanup.OFF

internal fun isEnabled(
    thresholdMb: Int,
    periodDays: Int,
): Boolean =
    sanitizeThresholdMb(thresholdMb) > ImageCacheCleanup.OFF ||
        sanitizePeriodDays(periodDays) > ImageCacheCleanup.OFF

internal fun thresholdBytes(thresholdMb: Int): Long = sanitizeThresholdMb(thresholdMb).toLong() * BYTES_PER_MB

internal fun isSizeReached(
    cacheBytes: Long,
    thresholdMb: Int,
): Boolean {
    val limit = thresholdBytes(thresholdMb)
    return limit > 0L && cacheBytes >= limit
}

internal fun cycleAnchor(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): Long =
    Calendar
        .getInstance(timeZone)
        .apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

internal fun isPeriodDue(
    nowMillis: Long,
    lastCleanMillis: Long,
    periodDays: Int,
): Boolean {
    val days = sanitizePeriodDays(periodDays)
    if (days == ImageCacheCleanup.OFF) return false
    // 缺少有效基准或时钟回拨时，不能用负差值或异常时间戳触发清理。
    if (lastCleanMillis <= 0L || nowMillis < lastCleanMillis) return false
    return nowMillis - lastCleanMillis >= days.toLong() * MILLIS_PER_DAY
}
