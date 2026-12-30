package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean

/** 书架阅读状态筛选。 */
enum class BookshelfFilter {
    ALL,
    UNREAD,
    READ,
    CAUGHT_UP,
    HAS_UPDATE,
    ;

    /** 读过包含已追平与有更新，未读只对应无阅读记录。 */
    fun matches(state: BookshelfReadState): Boolean =
        when (this) {
            ALL -> true
            UNREAD -> state == BookshelfReadState.UNREAD
            READ -> state != BookshelfReadState.UNREAD
            CAUGHT_UP -> state == BookshelfReadState.CAUGHT_UP
            HAS_UPDATE -> state == BookshelfReadState.HAS_UPDATE
        }
}

/** 单项阅读状态；判定顺序固定为无记录、追平、有更新、其他已读。 */
enum class BookshelfReadState {
    UNREAD,
    READ,
    CAUGHT_UP,
    HAS_UPDATE,
}

/** 与原有本机记录键保持一致，漫画为 1、轻小说为 2；缺少有效 UUID 时不生成键，避免空白键串书。 */
internal fun bookshelfReadRecordKey(item: MangaAdapterBean): String? {
    val uuid = item.mUuid?.takeIf { it.isNotBlank() } ?: return null
    return "${if (item.mIsComic == true) 1 else 2}:$uuid"
}

/** 本机非空白阅读记录优先；无有效记录键或本地记录空白时回退到条目携带的最近阅读名。 */
internal fun bookshelfReadName(
    item: MangaAdapterBean,
    localReadNames: Map<String, String>,
): String {
    val localReadName = bookshelfReadRecordKey(item)?.let { key -> localReadNames[key] }.orEmpty()
    return localReadName.ifBlank { item.mLastBrowerName.orEmpty() }
}

/** 使用与角标相同的判断逻辑分类，保证“有更新”与角标一致。 */
internal fun classifyBookshelfReadState(
    item: MangaAdapterBean,
    localReadNames: Map<String, String>,
    loggedIn: Boolean = true,
): BookshelfReadState {
    val readName = bookshelfReadName(item, localReadNames)
    if (readName.isEmpty()) return BookshelfReadState.UNREAD
    val latest = item.mLastChapterName.orEmpty()
    if (latest.isNotEmpty() && readName == latest) return BookshelfReadState.CAUGHT_UP
    if (showUpdateBadge(loggedIn, latest, readName)) return BookshelfReadState.HAS_UPDATE
    return BookshelfReadState.READ
}

/** 角标与“有更新”筛选共用的唯一判定。 */
internal fun showUpdateBadge(
    loggedIn: Boolean,
    latest: String,
    read: String,
): Boolean = loggedIn && latest.isNotEmpty() && read.isNotEmpty() && read != latest

/** 已加载快照最后一项在原分页列表中的下标，需计入前置占位。 */
internal fun lastLoadedItemIndex(
    placeholdersBefore: Int,
    loadedItemCount: Int,
    totalItemCount: Int,
): Int? {
    if (placeholdersBefore < 0 || loadedItemCount <= 0) return null
    val index = placeholdersBefore + loadedItemCount - 1
    return index.takeIf { it in 0 until totalItemCount }
}

/** 已加载快照第一项下标；存在前置占位且有已加载项时用于触发前页加载。 */
internal fun firstLoadedItemIndex(
    placeholdersBefore: Int,
    loadedItemCount: Int,
    totalItemCount: Int,
): Int? {
    if (placeholdersBefore <= 0 || loadedItemCount <= 0) return null
    return placeholdersBefore.takeIf { it in 0 until totalItemCount }
}
