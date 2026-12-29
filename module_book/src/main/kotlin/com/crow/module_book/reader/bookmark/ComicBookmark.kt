package com.crow.module_book.reader.bookmark

import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.reader.mode.perComicReaderModeKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 漫画书签独立存储前缀，与本书阅读模式等其它本地配置隔离。 */
const val COMIC_BOOKMARK_KEY_PREFIX = "book_comic_bookmarks_v1"

private const val COMIC_BOOKMARK_SCHEMA_VERSION = 1

@Serializable
data class ComicBookmark(
    val chapterUuid: String,
    val chapterName: String,
    val page: Int,
    val createdAt: Long,
    val nextUuid: String = "",
    val prevUuid: String = "",
) {
    /** 同一话同一页只允许存在一条书签，同时用作列表稳定键。 */
    val positionKey: String
        get() = "$chapterUuid#$page"

    fun sameLocation(other: ComicBookmark): Boolean = chapterUuid == other.chapterUuid && page == other.page

    fun hasValidLocation(): Boolean = chapterUuid.isNotBlank() && page >= 1
}

@Serializable
data class ComicBookmarkPayload(
    val version: Int = COMIC_BOOKMARK_SCHEMA_VERSION,
    val bookmarks: List<ComicBookmark> = emptyList(),
)

sealed interface ComicBookmarkDecodeResult {
    object Empty : ComicBookmarkDecodeResult

    data class Success(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkDecodeResult

    object Corrupted : ComicBookmarkDecodeResult
}

private val comicBookmarkJson = Json { ignoreUnknownKeys = true }

/** 空串视为尚未保存；任何解析异常或非法内容都按损坏处理，调用方不得覆盖原值。 */
fun decodeComicBookmarks(raw: String?): ComicBookmarkDecodeResult {
    if (raw.isNullOrBlank()) return ComicBookmarkDecodeResult.Empty
    return try {
        val payload = comicBookmarkJson.decodeFromString(ComicBookmarkPayload.serializer(), raw)
        when {
            payload.version != COMIC_BOOKMARK_SCHEMA_VERSION -> ComicBookmarkDecodeResult.Corrupted
            payload.bookmarks.any { !it.hasValidLocation() } -> ComicBookmarkDecodeResult.Corrupted
            payload.bookmarks
                .map { it.positionKey }
                .toSet()
                .size != payload.bookmarks.size ->
                ComicBookmarkDecodeResult.Corrupted
            else -> ComicBookmarkDecodeResult.Success(payload.bookmarks)
        }
    } catch (_: Exception) {
        ComicBookmarkDecodeResult.Corrupted
    }
}

fun encodeComicBookmarks(bookmarks: List<ComicBookmark>): String =
    comicBookmarkJson.encodeToString(
        ComicBookmarkPayload.serializer(),
        ComicBookmarkPayload(bookmarks = bookmarks),
    )

sealed interface ComicBookmarkAddResult {
    data class Added(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkAddResult

    data class Duplicate(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkAddResult

    object Invalid : ComicBookmarkAddResult
}

/** 新书签置顶；同一话同一页命中重复时不修改既有列表。 */
fun addComicBookmark(
    existing: List<ComicBookmark>,
    bookmark: ComicBookmark,
): ComicBookmarkAddResult {
    if (!bookmark.hasValidLocation()) return ComicBookmarkAddResult.Invalid
    if (existing.any { it.sameLocation(bookmark) }) {
        return ComicBookmarkAddResult.Duplicate(existing)
    }
    return ComicBookmarkAddResult.Added(listOf(bookmark) + existing)
}

fun removeComicBookmark(
    existing: List<ComicBookmark>,
    bookmark: ComicBookmark,
): List<ComicBookmark> = existing.filterNot { it.sameLocation(bookmark) }

/**
 * 复用本书阅读模式的账号+作品编码，再叠加书签独立前缀。
 * 账号为空串时仍参与长度编码，游客与登录账号、不同作品之间互不串读。
 */
fun comicBookmarkStorageKey(
    account: String,
    comicUuid: String,
    pathword: String,
): String? =
    perComicReaderModeKey(account, comicUuid, pathword)?.let {
        "$COMIC_BOOKMARK_KEY_PREFIX:$it"
    }

/**
 * 账号快照同时固定阅读器账号与偏好账号，二者必须一致（空串或空值游客也参与比较）。
 * 快照只在主线程读取后传入后台，避免后台线程触碰界面状态。
 */
data class ComicBookmarkAccountSnapshot(
    val readerAccount: String,
    val copyName: String?,
) {
    val isMatched: Boolean
        get() = readerAccount == copyName.orEmpty()

    fun isSameMatchedAccount(other: ComicBookmarkAccountSnapshot): Boolean =
        isMatched && other.isMatched && readerAccount == other.readerAccount
}

/** 跨话跳转只替换目标章节与前后话标识，保留书名、作品标识与离线状态。 */
fun ComicActivityInfo.forComicBookmarkJump(bookmark: ComicBookmark): ComicActivityInfo =
    copy(
        mSubTitle = bookmark.chapterName,
        mChapterCurrentUuid = bookmark.chapterUuid,
        mChapterNextUuid = bookmark.nextUuid,
        mChapterPrevUuid = bookmark.prevUuid,
    )

sealed interface ComicBookmarkJumpPlan {
    data class SeekCurrent(
        val page: Int,
    ) : ComicBookmarkJumpPlan

    data class OpenChapter(
        val info: ComicActivityInfo,
        val targetPage: Int,
    ) : ComicBookmarkJumpPlan

    object PositionNotReady : ComicBookmarkJumpPlan

    object InvalidLocation : ComicBookmarkJumpPlan
}

/** 同话定位：必须确认当前章节、有效页范围与画布跳页入口都已就绪。 */
fun planSameChapterComicBookmarkJump(
    bookmark: ComicBookmark,
    activeChapterUuid: String?,
    activePageCount: Int?,
    seekAvailable: Boolean,
): ComicBookmarkJumpPlan {
    if (!bookmark.hasValidLocation()) return ComicBookmarkJumpPlan.InvalidLocation
    if (activeChapterUuid.isNullOrBlank() || bookmark.chapterUuid != activeChapterUuid) {
        return ComicBookmarkJumpPlan.InvalidLocation
    }
    if (!seekAvailable) return ComicBookmarkJumpPlan.PositionNotReady
    val pageCount = activePageCount ?: return ComicBookmarkJumpPlan.PositionNotReady
    if (pageCount <= 0) return ComicBookmarkJumpPlan.PositionNotReady
    if (bookmark.page > pageCount) return ComicBookmarkJumpPlan.InvalidLocation
    return ComicBookmarkJumpPlan.SeekCurrent(bookmark.page)
}

/** 跨话定位：离线模式必须先确认本地目标页存在，在线模式直接构造目标章节参数。 */
fun planCrossChapterComicBookmarkJump(
    bookmark: ComicBookmark,
    currentInfo: ComicActivityInfo,
    offlineLocalPageCount: Int? = null,
): ComicBookmarkJumpPlan {
    if (!bookmark.hasValidLocation()) return ComicBookmarkJumpPlan.InvalidLocation
    if (currentInfo.offlineOnly) {
        val localCount = offlineLocalPageCount ?: return ComicBookmarkJumpPlan.InvalidLocation
        if (localCount < bookmark.page) return ComicBookmarkJumpPlan.InvalidLocation
    }
    return ComicBookmarkJumpPlan.OpenChapter(
        info = currentInfo.forComicBookmarkJump(bookmark),
        targetPage = bookmark.page,
    )
}
