package com.crow.module_book.ui.helper

import android.os.SystemClock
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

    fun record(chapter: MangaXChapterEntity) {
        if (chapter.mBookUuid.isBlank() || chapter.mChapterCurrentUuid.isBlank()) return
        writes.launch {
            if (chapter.mAccount == MangaXPreferencesConfig.mCopyName) {
                appMangaXDatabase.mChapterDao.upSertChapter(chapter)
            }
        }
    }

    private fun today(calendar: Calendar) = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)

    private fun key(account: String) = "reading-day:${account.length}:$account"

    fun readDay(account: String): ReadingDay {
        val day = today(Calendar.getInstance())
        val raw = baseMMKV.getString(key(account), null)
        return raw
            ?.let { runCatching { Json.decodeFromString(ReadingDay.serializer(), it) }.getOrNull() }
            ?.takeIf { it.day == day } ?: ReadingDay(day)
    }

    @Synchronized
    fun addTime(
        account: String,
        section: Int,
        duration: Long,
    ) {
        // 零时长或负时长不落盘，避免切章和定时刷新产生无意义的写入。
        if (duration <= 0L || MangaXPreferencesConfig.mCopyName != account) return
        val calendar = Calendar.getInstance()
        val now = calendar.timeInMillis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val valid = duration.coerceAtMost(now - calendar.timeInMillis)
        // 跨日截断后为零的片段同样不计入当天账目。
        if (valid <= 0L) return
        val day = readDay(account).add(today(calendar), section, valid)
        baseMMKV.putString(key(account), Json.encodeToString(ReadingDay.serializer(), day))
    }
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
    private var covered = false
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
    private val breakIntervalMinutes: () -> Int = { ReadingBreakInterval.OFF },
    private val onBreakReminder: () -> Unit = {},
) : DefaultLifecycleObserver {
    private val clock = ReadingClock()
    private val breakReminder = ReadingBreakReminder(breakIntervalMinutes)
    private var timer: Job? = null

    // 设置和目录面板不会触发 Activity 暂停，打开和关闭时都要划分计时区间。
    fun setCovered(value: Boolean) {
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
        clock.interaction(SystemClock.elapsedRealtime())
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
            if (breakReminder.onValidReading(tally.duration, active)) onBreakReminder()
            return
        }
        if (active && breakReminder.onActiveReadingResumed()) onBreakReminder()
    }
}
