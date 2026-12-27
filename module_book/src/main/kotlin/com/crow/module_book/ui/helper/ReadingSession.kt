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
        if (MangaXPreferencesConfig.mCopyName != account) return
        val calendar = Calendar.getInstance()
        val now = calendar.timeInMillis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val day = readDay(account).add(today(calendar), section, duration.coerceAtMost(now - calendar.timeInMillis))
        baseMMKV.putString(key(account), Json.encodeToString(ReadingDay.serializer(), day))
    }
}

/** 首次显示正文后才计时，阅读器进入后台立即停止。 */
internal class ReadingSession(
    private val account: String,
) : DefaultLifecycleObserver {
    private var timer: Job? = null
    private var current: Int? = null
    private var started = 0L
    private var covered = false

    // 设置和目录面板不会触发 Activity 暂停，打开和关闭时都要划分计时区间。
    fun setCovered(value: Boolean) {
        if (covered == value) return
        flush()
        covered = value
    }

    fun show(section: String) {
        val next = section.hashCode()
        if (next == current) return
        flush()
        current = next
        if (timer != null) flush()
    }

    override fun onResume(owner: LifecycleOwner) {
        started = SystemClock.elapsedRealtime()
        timer =
            owner.lifecycleScope.launch {
                while (true) {
                    delay(30_000)
                    flush()
                }
            }
    }

    override fun onPause(owner: LifecycleOwner) {
        flush()
        timer?.cancel()
        timer = null
    }

    private fun flush() {
        val now = SystemClock.elapsedRealtime()
        if (timer != null && !covered) current?.let { ReadingJournal.addTime(account, it, now - started) }
        started = now
    }
}
