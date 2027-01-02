package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean

/** 书架筛选：阅读状态与已下载互相独立，已下载由下载存储结果单独判定。 */
enum class BookshelfFilter {
    ALL,
    UNREAD,
    READ,
    CAUGHT_UP,
    HAS_UPDATE,
    DOWNLOADED,

    // 追加在末尾以保持既有枚举名与序号不变，兼容按名称或序号持久化的历史数据
    READING,
    ;

    /** 读过包含已追平与有更新；阅读中只取真正在读与有更新，排除未读和已追平；已下载不按阅读状态命中。 */
    fun matches(state: BookshelfReadState): Boolean =
        when (this) {
            ALL -> true
            UNREAD -> state == BookshelfReadState.UNREAD
            READ -> state != BookshelfReadState.UNREAD
            CAUGHT_UP -> state == BookshelfReadState.CAUGHT_UP
            HAS_UPDATE -> state == BookshelfReadState.HAS_UPDATE
            DOWNLOADED -> false
            READING -> state == BookshelfReadState.READ || state == BookshelfReadState.HAS_UPDATE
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

/** 已下载查询的原始键：漫画取 mUuid，小说取 mPathword；空白键不参与查询也不参与匹配。 */
internal fun bookshelfDownloadKey(
    item: MangaAdapterBean,
    isComic: Boolean,
): String? {
    val rawKey = if (isComic) item.mUuid else item.mPathword
    return rawKey?.takeIf { it.isNotBlank() }
}

/** 从已加载分页快照收集去重后的候选原始键，保持首次出现顺序，避免重复批量查询。 */
internal fun bookshelfDownloadCandidates(
    items: List<MangaAdapterBean>,
    isComic: Boolean,
): Set<String> =
    items.mapNotNullTo(LinkedHashSet()) { item ->
        bookshelfDownloadKey(item, isComic)
    }

/** 已下载结果只保留候选快照中命中原始键的条目，不改变快照顺序。 */
internal fun filterDownloadedBookshelfItems(
    items: List<MangaAdapterBean>,
    isComic: Boolean,
    downloadedKeys: Set<String>,
): List<MangaAdapterBean> {
    if (downloadedKeys.isEmpty()) return emptyList()
    return items.filter { item ->
        val key = bookshelfDownloadKey(item, isComic)
        key != null && key in downloadedKeys
    }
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

/** 全部书架包含前置分页占位，筛选结果仅包含当前快照中的命中项，二者下标不能混用。 */
internal class BookshelfFilterAnchor<T : Any>(
    initialFilter: List<T>?,
    initialKey: Any? = if (initialFilter == null) null else Unit,
) {
    private var previous = initialFilter
    private var previousKey = initialKey
    private var unfilteredIndex = 0
    private var awaitingMatches = false

    fun update(
        firstVisible: Int,
        placeholdersBefore: Int,
        loaded: List<T>,
        filtered: List<T>?,
        filterKey: Any? = if (filtered == null) null else Unit,
        filterPending: Boolean = false,
    ): Int? {
        val old = previous
        val oldKey = previousKey
        previous = filtered
        previousKey = filterKey
        if (oldKey == filterKey && !awaitingMatches) return null
        // 首次扫描下载目录时暂时没有匹配项，扫描结束后再落到对应作品。
        awaitingMatches = filterPending && filtered?.isEmpty() == true

        // 空筛选没有可见条目，保留上次有效的原列表位置。
        if (old == null) {
            unfilteredIndex = firstVisible
        } else {
            val anchor = old.getOrNull(firstVisible) ?: old.lastOrNull()
            val index = anchor?.let(loaded::indexOf) ?: -1
            if (index >= 0) unfilteredIndex = placeholdersBefore + index
        }
        if (loaded.isEmpty()) return null

        val local = (unfilteredIndex - placeholdersBefore).coerceIn(0, loaded.lastIndex)
        if (filtered == null) return placeholdersBefore + local
        if (filtered.isEmpty()) return null

        // 筛选保留原顺序，原条目消失时选择后面最近的匹配项。
        var match = 0
        for (index in 0 until local) {
            if (match == filtered.lastIndex) break
            if (loaded[index] == filtered[match]) match++
        }
        return match
    }
}
