package com.crow.module_book.ui.compose

// 最近阅读的稳定标识：书目或最新时间戳变化都视为出现新的最近阅读，用于重置到最新一册。
internal data class RecentReadingStamp(
    val bookUuid: String,
    val updatedAt: Long,
)

// 沿用按账号长度加前缀的键格式，避免不同账号或类型之间发生键冲突。
internal fun recentReadingHideKey(
    account: String,
    type: Int,
): String = "recent-hidden:${account.length}:$account:$type"

// 隐藏整个续读栏只认最近一条的更新时间；新的阅读时间出现后自动恢复显示。
internal fun shouldHideRecentReading(
    dismissedAt: Long,
    latestUpdatedAt: Long,
): Boolean = dismissedAt == latestUpdatedAt

// 分页下标限定在有效范围内，列表缩短或清空时回落到最近的一册。
internal fun recentReadingPageIndex(
    currentPage: Int,
    pageCount: Int,
): Int =
    if (pageCount <= 0) {
        0
    } else {
        currentPage.coerceIn(0, pageCount - 1)
    }

// 保留查询返回的稳定顺序，过滤切换账号瞬间可能到达的旧账号数据并保证书目键唯一。
internal fun <T> selectRecentReadingItems(
    expectedAccount: String,
    items: List<T>,
    accountOf: (T) -> String,
    bookUuidOf: (T) -> String,
    limit: Int = 3,
): List<T> {
    if (limit <= 0) return emptyList()
    return items
        .asSequence()
        .filter { accountOf(it) == expectedAccount }
        .distinctBy(bookUuidOf)
        .take(limit)
        .toList()
}
