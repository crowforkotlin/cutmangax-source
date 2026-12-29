package com.crow.module_main.ui.compose.history

/** 撤销期隐藏键：账号 + 类型 + 作品 uuid，避免误隐藏另一个 Tab 或另一个账号的同名条目。 */
internal data class LocalHistoryDeleteKey(
    val account: String,
    val novel: Boolean,
    val uuid: String,
)

/** 由待删条目生成隐藏键；类型由调用方按当前列表传入。 */
internal fun localHistoryDeleteKey(
    item: LocalHistoryItem,
    novel: Boolean,
): LocalHistoryDeleteKey = LocalHistoryDeleteKey(item.mAccount, novel, item.mUuid)

/**
 * 撤销期间仅过滤展示列表，不修改原始快照。
 * 隐藏键与当前列表类型不一致时直接返回原列表，保证另一个 Tab 不受影响。
 */
internal fun filterVisibleLocalHistory(
    items: List<LocalHistoryItem>,
    novel: Boolean,
    hiddenKey: LocalHistoryDeleteKey?,
): List<LocalHistoryItem> {
    if (hiddenKey == null || hiddenKey.novel != novel) return items
    return items.filterNot { item ->
        item.mAccount == hiddenKey.account && item.mUuid == hiddenKey.uuid
    }
}

/** 原条目仍以相同内容存在于当前快照中，才允许按它执行延迟清理。 */
internal fun isLocalHistoryItemUnchanged(
    snapshot: LocalHistorySnapshot?,
    original: LocalHistoryItem,
    novel: Boolean,
): Boolean {
    val items = if (novel) snapshot?.mNovels else snapshot?.mComics
    val current =
        items.orEmpty().firstOrNull { item ->
            item.mAccount == original.mAccount && item.mUuid == original.mUuid
        }
    return current == original
}

/** 提交清理前同时校验当前账号与原条目内容，防止换账号或阅读进度更新后误删。 */
internal fun canCommitLocalHistoryDelete(
    activeAccount: String,
    original: LocalHistoryItem,
    novel: Boolean,
    snapshot: LocalHistorySnapshot?,
): Boolean =
    activeAccount == original.mAccount &&
        isLocalHistoryItemUnchanged(snapshot, original, novel)

/** 清理成功后从快照中移除目标作品；返回新对象，不就地修改旧快照。 */
internal fun LocalHistorySnapshot.removeLocalHistoryItem(
    original: LocalHistoryItem,
    novel: Boolean,
): LocalHistorySnapshot {
    val matches: (LocalHistoryItem) -> Boolean = { item ->
        item.mAccount == original.mAccount && item.mUuid == original.mUuid
    }
    return if (novel) {
        copy(mNovels = mNovels.filterNot(matches))
    } else {
        copy(mComics = mComics.filterNot(matches))
    }
}

/** 游客清理小说进度时需传入未过滤的原列表，避免展示过滤影响进度存储的路径集合。 */
internal fun guestNovelPaths(
    account: String,
    originalNovels: List<LocalHistoryItem>,
): List<String> =
    if (account.isEmpty()) {
        originalNovels.mapNotNull { it.mPathWord }
    } else {
        emptyList()
    }
