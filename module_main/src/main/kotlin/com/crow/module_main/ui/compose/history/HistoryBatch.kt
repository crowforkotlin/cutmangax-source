package com.crow.module_main.ui.compose.history

/**
 * 本机历史记录的一次完整读取结果。
 *
 * 读取与展示分离后，批量管理可以固定一份选中时基线，再与确认时的最新快照逐条比对。
 */
internal data class LocalHistorySnapshot(
    val mComics: List<LocalHistoryItem>,
    val mNovels: List<LocalHistoryItem>,
)

/**
 * 批量管理面板的选择状态。
 *
 * 打开面板时固定当前账号、当前分类与候选条目；后续选择只记录稳定键，
 * 避免把搜索过滤结果、另一标签或另一账号的条目混入删除范围。
 */
internal data class LocalHistoryBatchState(
    val account: String,
    val novel: Boolean,
    val items: List<LocalHistoryItem>,
    val selectedKeys: Set<LocalHistoryDeleteKey> = emptySet(),
) {
    /** 已选数量：用于按钮可用性与二次确认文案。 */
    val selectedCount: Int
        get() = selectedKeys.size

    /** 候选非空且全部选中时才视为全选。 */
    val allSelected: Boolean
        get() = items.isNotEmpty() && selectedCount == items.size
}

/**
 * 返回批量面板可见的候选项：只取当前账号、当前分类的本机记录。
 *
 * 隐藏键仅用于单条撤销期间的展示保护；批量入口与撤销互斥，仍保留过滤以防状态串用。
 */
internal fun localHistoryBatchCandidates(
    snapshot: LocalHistorySnapshot?,
    account: String,
    novel: Boolean,
    hiddenKey: LocalHistoryDeleteKey? = null,
): List<LocalHistoryItem> {
    val source = if (novel) snapshot?.mNovels.orEmpty() else snapshot?.mComics.orEmpty()
    return source.filter { item ->
        item.mAccount == account &&
            !(
                hiddenKey != null &&
                    hiddenKey.account == account &&
                    hiddenKey.novel == novel &&
                    hiddenKey.uuid == item.mUuid
            )
    }
}

/** 切换单条选中状态；账号、分类或候选范围之外的键直接忽略。 */
internal fun LocalHistoryBatchState.toggleSelection(key: LocalHistoryDeleteKey): LocalHistoryBatchState {
    if (key.account != account || key.novel != novel) return this
    if (items.none { item -> localHistoryDeleteKey(item, novel) == key }) return this
    val next = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    return copy(selectedKeys = next)
}

/** 全选或取消全选只作用于当前候选集合，不触碰其它账号与分类。 */
internal fun LocalHistoryBatchState.selectAll(selected: Boolean): LocalHistoryBatchState {
    val available = items.map { item -> localHistoryDeleteKey(item, novel) }.toSet()
    return copy(selectedKeys = if (selected) available else emptySet())
}

/** 批量删除提交前的校验结果。 */
internal sealed class LocalHistoryBatchValidation {
    /** 校验通过：携带本次唯一一次读取的最新快照与已确认的选中条目。 */
    data class Valid(
        val snapshot: LocalHistorySnapshot,
        val items: List<LocalHistoryItem>,
    ) : LocalHistoryBatchValidation()

    /** 校验失败：latest 非空时可直接刷新界面；为空表示读取失败，需要重新读库。 */
    data class Invalid(
        val latest: LocalHistorySnapshot?,
    ) : LocalHistoryBatchValidation()
}

/**
 * 批量删除前的整批安全校验。
 *
 * 严格核对当前账号、当前分类、书籍稳定标识与选中时记录内容；最新快照与选中时基线
 * 只要有任何差异就整批中止，宁可刷新让用户重选，也不按旧选择误删新进度。
 */
internal fun validateLocalHistoryBatchDelete(
    activeAccount: String,
    state: LocalHistoryBatchState,
    latest: LocalHistorySnapshot?,
): LocalHistoryBatchValidation {
    if (latest == null || activeAccount != state.account) {
        return LocalHistoryBatchValidation.Invalid(latest)
    }
    if (state.selectedKeys.isEmpty()) {
        return LocalHistoryBatchValidation.Invalid(latest)
    }
    val latestCategory = if (state.novel) latest.mNovels else latest.mComics
    // 只比较当前账号、当前分类；其它账号与另一分类不在本次删除范围
    val current = latestCategory.filter { item -> item.mAccount == state.account }
    // 选中时基线必须与最新快照完全一致，任一记录变化都整批中止
    if (current != state.items) {
        return LocalHistoryBatchValidation.Invalid(latest)
    }
    // 书籍稳定标识在当前分类内必须唯一，否则无法确定删除目标
    if (current.map { item -> item.mUuid }.toSet().size != current.size) {
        return LocalHistoryBatchValidation.Invalid(latest)
    }
    val selected = current.filter { item -> localHistoryDeleteKey(item, state.novel) in state.selectedKeys }
    // 当前分类稳定标识唯一且选中键为集合，数量一致即可确认每个键都在当前候选内，
    // 跨账号、跨分类或脱离候选的键会因少命中而被整批拒绝
    if (selected.size != state.selectedKeys.size) {
        return LocalHistoryBatchValidation.Invalid(latest)
    }
    return LocalHistoryBatchValidation.Valid(latest, selected)
}

/**
 * 批量成功后从最新快照中移除已确认条目。
 *
 * 同时匹配账号与稳定标识且只改当前分类，另一账号同 UUID 或另一分类记录保持不变。
 */
internal fun LocalHistorySnapshot.removeLocalHistoryItems(
    items: List<LocalHistoryItem>,
    novel: Boolean,
): LocalHistorySnapshot {
    if (items.isEmpty()) return this
    val targets = items.map { item -> item.mAccount to item.mUuid }.toSet()
    val matches: (LocalHistoryItem) -> Boolean = { item ->
        (item.mAccount to item.mUuid) in targets
    }
    return if (novel) {
        copy(mNovels = mNovels.filterNot(matches))
    } else {
        copy(mComics = mComics.filterNot(matches))
    }
}
