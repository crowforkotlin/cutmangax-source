package com.crow.module_book.ui.helper

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.coroutine.baseCoroutineException
import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Calendar

@Serializable
internal data class ReadingDay(
    val day: Int,
    val elapsed: Long = 0,
    val sections: Set<Int> = emptySet(),
) {
    fun add(
        today: Int,
        section: Int,
        duration: Long,
    ): ReadingDay {
        val base = if (today == day) this else ReadingDay(today)
        return base.copy(elapsed = base.elapsed + duration.coerceAtLeast(0), sections = base.sections + section)
    }
}

/** 页面可能在第一次写入完成前就关闭，按实际阅读顺序串行落盘。 */
internal object ReadingJournal {
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1) + baseCoroutineException)
    private val archiveSerializer = ListSerializer(ReadingDaySummary.serializer())

    // 当天记录与全年归档分开加锁且只保护存储读写，避免归档重写阻塞主线程读取当天记录。
    private val currentLock = Any()
    private val archiveLock = Any()

    fun record(chapter: MangaXChapterEntity) {
        if (chapter.mBookUuid.isBlank() || chapter.mChapterCurrentUuid.isBlank()) return
        writes.launch {
            if (chapter.mAccount == MangaXPreferencesConfig.mCopyName) {
                appMangaXDatabase.mChapterDao.upSertChapter(chapter)
            }
        }
    }

    private fun key(account: String) = "reading-day:${account.length}:$account"

    private fun archiveKey(account: String) = "reading-history:${account.length}:$account"

    private fun decodeCurrent(account: String): ReadingDay? {
        val raw = synchronized(currentLock) { baseMMKV.getString(key(account), null) }
        return raw?.let { runCatching { Json.decodeFromString(ReadingDay.serializer(), it) }.getOrNull() }
    }

    private fun writeCurrent(
        account: String,
        day: ReadingDay,
    ) {
        val raw = Json.encodeToString(ReadingDay.serializer(), day)
        synchronized(currentLock) { baseMMKV.putString(key(account), raw) }
    }

    fun readDay(account: String): ReadingDay {
        val day = ReadingStatisticsRules.dayCode(Calendar.getInstance())
        return decodeCurrent(account)?.takeIf { it.day == day } ?: ReadingDay(day)
    }

    fun addTime(
        account: String,
        section: Int,
        duration: Long,
    ) {
        // 零时长或负时长不落盘，避免切章和定时刷新产生无意义的写入。
        if (duration <= 0L || MangaXPreferencesConfig.mCopyName != account) return
        val calendar = Calendar.getInstance()
        val now = calendar.timeInMillis
        val midnight = calendar.clone() as Calendar
        midnight.set(Calendar.HOUR_OF_DAY, 0)
        midnight.set(Calendar.MINUTE, 0)
        midnight.set(Calendar.SECOND, 0)
        midnight.set(Calendar.MILLISECOND, 0)
        val valid = duration.coerceAtMost(now - midnight.timeInMillis)
        // 跨日截断后为零的片段同样不计入当天账目。
        if (valid <= 0L) return
        val today = ReadingStatisticsRules.dayCode(calendar)
        // 账号、事件日历与截断时长在调用线程绑定，串行 IO 延迟执行也不会串账号或跨到次日。
        writes.launch {
            addCaptured(account, section, valid, today, calendar)
        }
    }

    private fun addCaptured(
        account: String,
        section: Int,
        valid: Long,
        today: Int,
        calendar: Calendar,
    ) {
        val stored = decodeCurrent(account)
        // 先归档旧日再写当天，串行执行保证并发心跳不会覆盖累计时长或丢失旧日摘要。
        if (stored != null && stored.day < today && stored.elapsed > 0L) {
            archiveOld(account, stored, calendar)
        }
        val storedToday = stored?.takeIf { it.day == today }
        val base =
            if (storedToday == null) {
                ReadingDay(today)
            } else {
                storedToday.copy(elapsed = storedToday.elapsed.coerceIn(0L, Long.MAX_VALUE - valid))
            }
        val day = base.add(today, section, valid)
        writeCurrent(account, day)
    }

    /** 统计读取会解析当天记录和有限历史摘要，调用方应放在 IO 线程执行。 */
    fun readStatistics(account: String): ReadingPeriods {
        val calendar = Calendar.getInstance()
        val today = ReadingStatisticsRules.dayCode(calendar)
        // 先读当天再读归档，与写入“先归档旧日、后覆盖当天”的顺序配合，避免跨日瞬间漏算旧日。
        val stored = decodeCurrent(account)?.toSummary()
        // 升级前的单条旧日记录尚未迁移时也参与统计，按天合并时不会与归档重复。
        val legacy = listOfNotNull(stored?.takeIf { it.day != today })
        return ReadingStatisticsRules.periods(
            archive = readArchive(account) + legacy,
            today = stored?.takeIf { it.day == today },
            calendar = calendar,
        )
    }

    private fun archiveOld(
        account: String,
        stored: ReadingDay,
        calendar: Calendar,
    ) {
        val previous = stored.toSummary().takeIf { it.elapsedMs > 0L } ?: return
        val updated = ReadingStatisticsRules.archive(readArchive(account), previous, calendar)
        val raw = Json.encodeToString(archiveSerializer, updated)
        synchronized(archiveLock) { baseMMKV.putString(archiveKey(account), raw) }
    }

    private fun readArchive(account: String): List<ReadingDaySummary> {
        val raw = synchronized(archiveLock) { baseMMKV.getString(archiveKey(account), null) }
        if (raw == null) return emptyList()
        return runCatching { Json.decodeFromString(archiveSerializer, raw) }.getOrDefault(emptyList())
    }

    private fun ReadingDay.toSummary() = ReadingDaySummary(day, elapsed, sections.size)
}

/**
 * 纯单调时钟的阅读计时器，不依赖 Android 或协程，便于直接验证超时与切章账目。
 *
 * 只有前台、未被面板覆盖且已有正文时才计时；空闲超过阈值后停在最后一次有效操作时刻，
 * 下一次有效操作从当下重新计时，不补记中间空闲。
 */
internal class ReadingClock(
    private val timeoutMs: Long = IDLE_TIMEOUT_MS,
) {
    internal data class Tally(
        val section: String,
        val duration: Long,
    )

    private var foreground = false
    var covered = false
        private set
    private var section: String? = null
    private var activeStart: Long? = null
    private var lastInteraction = 0L
    private var pending = 0L

    private val timing get() = foreground && !covered && section != null

    fun onResume(now: Long) {
        if (foreground) return
        foreground = true
        startIfReady(now)
    }

    fun onPause(now: Long): Tally? {
        if (!foreground) return null
        val drained = if (timing) settle(now) else 0L
        foreground = false
        activeStart = null
        pending = 0L
        return tally(drained)
    }

    fun setCovered(
        value: Boolean,
        now: Long,
    ): Tally? {
        if (covered == value) return null
        if (value) {
            val drained = if (timing) settle(now) else 0L
            covered = true
            activeStart = null
            pending = 0L
            return tally(drained)
        }
        covered = false
        startIfReady(now)
        return null
    }

    fun show(
        next: String,
        now: Long,
    ): Tally? {
        val previous = section
        if (previous == next) return null
        val drained = if (previous != null && timing) settle(now) else 0L
        section = next
        if (previous == null) {
            startIfReady(now)
        } else if (!timing) {
            activeStart = null
        }
        return tally(drained, previous)
    }

    fun interaction(now: Long) {
        if (!timing) return
        val start = activeStart
        if (start == null) {
            activeStart = now
            lastInteraction = now
            return
        }
        val deadline = lastInteraction + timeoutMs
        if (now >= deadline) {
            if (deadline > start) pending += deadline - start
            activeStart = now
            lastInteraction = now
        } else if (now > lastInteraction) {
            lastInteraction = now
        }
    }

    /** 当前是否处于前台、未覆盖且未空闲的有效阅读状态。 */
    fun isActiveReading(now: Long): Boolean = timing && activeStart != null && now < lastInteraction + timeoutMs

    fun flush(now: Long): Tally? {
        if (!timing) return null
        return tally(settle(now))
    }

    private fun startIfReady(now: Long) {
        if (!timing) return
        activeStart = now
        lastInteraction = now
    }

    private fun settle(now: Long): Long {
        val start = activeStart
        if (start != null) {
            val deadline = lastInteraction + timeoutMs
            val end = minOf(now, deadline)
            if (end > start) pending += end - start
            activeStart = if (now >= deadline) null else now
        }
        val drained = pending
        pending = 0L
        return drained
    }

    private fun tally(
        duration: Long,
        target: String? = section,
    ): Tally? = if (target != null && duration > 0L) Tally(target, duration) else null

    companion object {
        const val IDLE_TIMEOUT_MS = 5 * 60 * 1000L
    }
}

/** 首次显示正文后才计时，空闲超时、暂停或面板覆盖时不累计。 */
internal class ReadingSession(
    private val account: String,
    breakIntervalMinutes: () -> Int = { ReadingBreakInterval.OFF },
    breakRevision: () -> Long = { 0L },
) : DefaultLifecycleObserver {
    private val clock = ReadingClock()
    private val breakReminder = ReadingBreakReminder(revision = breakRevision, intervalMinutes = breakIntervalMinutes)
    private var timer: Job? = null
    var breakVisible by mutableStateOf(false)
        private set

    fun snoozeBreak() {
        flush()
        breakReminder.snooze()
        breakVisible = false
    }

    fun dismissBreak() {
        flush()
        breakReminder.dismiss()
        breakVisible = false
    }

    // 设置和目录面板不会触发 Activity 暂停，打开和关闭时都要划分计时区间。
    fun setCovered(value: Boolean) {
        if (clock.covered == value) return
        val now = SystemClock.elapsedRealtime()
        val tally = clock.setCovered(value, now)
        record(tally, clock.isActiveReading(now))
    }

    fun show(section: String) {
        val now = SystemClock.elapsedRealtime()
        val tally = clock.show(section, now)
        record(tally, clock.isActiveReading(now))
    }

    /** 只更新内存中的空闲截止点，不逐次读取提醒间隔；到期的提醒留到下一次有效结算时补发。 */
    fun onUserInteraction() {
        val now = SystemClock.elapsedRealtime()
        val wasActive = clock.isActiveReading(now)
        clock.interaction(now)
        if (!wasActive) record(null, clock.isActiveReading(now))
    }

    override fun onResume(owner: LifecycleOwner) {
        val now = SystemClock.elapsedRealtime()
        clock.onResume(now)
        record(null, clock.isActiveReading(now))
        if (timer != null) return
        timer =
            owner.lifecycleScope.launch {
                while (true) {
                    delay(30_000)
                    flush()
                }
            }
    }

    override fun onPause(owner: LifecycleOwner) {
        val now = SystemClock.elapsedRealtime()
        val tally = clock.onPause(now)
        record(tally, clock.isActiveReading(now))
        timer?.cancel()
        timer = null
    }

    private fun flush() {
        val now = SystemClock.elapsedRealtime()
        val tally = clock.flush(now)
        record(tally, clock.isActiveReading(now))
    }

    private fun record(
        tally: ReadingClock.Tally?,
        active: Boolean,
    ) {
        if (tally != null && tally.duration > 0L) {
            ReadingJournal.addTime(account, tally.section.hashCode(), tally.duration)
        }
        breakReminder.onValidReading(tally?.duration ?: 0L, active)
        breakVisible = active && breakReminder.isShowing
    }
}
