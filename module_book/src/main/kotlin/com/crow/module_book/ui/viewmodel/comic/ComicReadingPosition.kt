package com.crow.module_book.ui.viewmodel.comic

import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import java.util.Date

/** 滚动时只改页码、偏移和时间，旧章节的写库快照不会被后续滚动改写。 */
internal class ComicReadingPosition {
    private var snapshot: MangaXMineReaderComicEntity? = null
    private var page = 0
    private var offset = 0
    private var updated = 0L
    private var dirty = false

    val current: Pair<Int, Int>?
        get() = if (snapshot != null) page to offset else null

    fun sameBook(
        account: String,
        book: String,
    ): Boolean = snapshot?.let { it.mAccount == account && it.mComicUUID == book } == true

    fun sameChapter(
        account: String,
        book: String,
        chapter: String,
    ): Boolean = sameBook(account, book) && snapshot?.mChapterUUID == chapter

    fun seed(saved: MangaXMineReaderComicEntity?) {
        snapshot = saved
        page = saved?.mChapterPagePosition ?: 0
        offset = saved?.mChapterPagePositionOffset ?: 0
        dirty = false
    }

    fun record(
        account: String,
        book: String,
        chapter: String,
        chapterId: Int,
        page: Int,
        offset: Int,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val previous = snapshot
        if (previous == null || previous.mChapterId != chapterId || !sameChapter(account, book, chapter)) {
            val time = Date(now)
            snapshot =
                MangaXMineReaderComicEntity(
                    mAccount = account,
                    mComicUUID = book,
                    mChapterUUID = chapter,
                    mChapterId = chapterId,
                    mChapterPagePosition = page,
                    mChapterPagePositionOffset = offset,
                    mUpdatedAt = time,
                    mCreatedAt = if (previous != null && sameBook(account, book)) previous.mCreatedAt else time,
                )
        } else if (this.page == page && this.offset == offset) {
            return false
        }
        this.page = page
        this.offset = offset
        updated = now
        dirty = true
        return true
    }

    fun takePending(): MangaXMineReaderComicEntity? {
        if (!dirty) return null
        dirty = false
        val last = checkNotNull(snapshot)
        if (last.mChapterPagePosition == page && last.mChapterPagePositionOffset == offset && last.mUpdatedAt.time == updated) return last
        return last.copy(mChapterPagePosition = page, mChapterPagePositionOffset = offset, mUpdatedAt = Date(updated))
    }
}
