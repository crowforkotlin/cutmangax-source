package com.crow.module_main.ui.compose.history

import com.crow.mangax.database.appMangaXDatabase
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingSync

/**
 * 本机历史删除的存储依赖网关。
 *
 * 抽成接口后测试可以用记录桩验证单条核心与批量核心只清理目标账号、目标分类与目标书，
 * 同时保护游客小说路径集合与待同步进度。
 */
internal interface LocalHistoryDeleteGate {
    fun clearSyncBook(
        account: String,
        novel: Boolean,
        path: String,
    )

    fun clearNovelProgress(
        account: String,
        path: String,
        guestPaths: List<String>,
    )

    /**
     * 批量清理小说进度。
     *
     * 默认逐条回退以兼容既有网关实现；生产网关覆写为单次存储扫描，避免逐条读取全部键。
     */
    fun clearNovelProgressBatch(
        account: String,
        paths: List<String>,
        guestPaths: List<String>,
    ) {
        paths.forEach { path -> clearNovelProgress(account, path, guestPaths) }
    }

    fun deleteComic(
        account: String,
        uuid: String,
    )

    fun deleteChapters(
        account: String,
        uuid: String,
        comic: Boolean,
    )
}

/** 生产环境网关：继续复用现有的同步进度、小说进度与 Room 删除实现。 */
private object DefaultLocalHistoryDeleteGate : LocalHistoryDeleteGate {
    override fun clearSyncBook(
        account: String,
        novel: Boolean,
        path: String,
    ) {
        ReadingSync.clearBook(account, novel = novel, path = path)
    }

    override fun clearNovelProgress(
        account: String,
        path: String,
        guestPaths: List<String>,
    ) {
        NovelProgressStore.clearBook(account, path, guestPaths)
    }

    override fun clearNovelProgressBatch(
        account: String,
        paths: List<String>,
        guestPaths: List<String>,
    ) {
        NovelProgressStore.clearBooks(account, paths, guestPaths)
    }

    override fun deleteComic(
        account: String,
        uuid: String,
    ) {
        appMangaXDatabase.mComicDao.deleteByComic(account, uuid)
    }

    override fun deleteChapters(
        account: String,
        uuid: String,
        comic: Boolean,
    ) {
        val type = if (comic) BookType.COMIC else BookType.NOVEL
        appMangaXDatabase.mChapterDao.deleteByBook(account, uuid, type)
    }
}

/**
 * 单条与批量共用的目标清理流程。
 *
 * 先清理同步记录与漫画页级记录，再执行小说进度清理，最后统一清理章级记录，
 * 保持单条既有调用顺序，同时让批量复用同一套目标处理规则。
 */
private fun deleteLocalHistoryTargets(
    account: String,
    novel: Boolean,
    items: List<LocalHistoryItem>,
    gate: LocalHistoryDeleteGate,
    clearNovelProgress: () -> Unit,
) {
    items.forEach { item ->
        val path = item.mPathWord.orEmpty()
        gate.clearSyncBook(account = account, novel = novel, path = path)
        if (!novel) gate.deleteComic(account = account, uuid = item.mUuid)
    }
    clearNovelProgress()
    items.forEach { item ->
        gate.deleteChapters(account = account, uuid = item.mUuid, comic = !novel)
    }
}

/**
 * 单条本机历史删除核心：单条撤销提交与批量删除共用同一实现。
 *
 * 调用方必须先在 IO 线程读取快照并完成账号与分类校验；这里不再读库，避免逐条重扫。
 * 单条继续调用兼容的逐条进度清理入口，游客路径仍基于未过滤的原小说列表收集一次。
 */
internal fun deleteLocalHistoryRecordCore(
    account: String,
    item: LocalHistoryItem,
    novel: Boolean,
    originalNovels: List<LocalHistoryItem>,
    gate: LocalHistoryDeleteGate = DefaultLocalHistoryDeleteGate,
) {
    // 不信任调用方传入的条目归属，账号不一致时直接拒绝，防止误删其它账号数据
    require(item.mAccount == account) { "本机历史账号不匹配" }
    // 游客进度清理必须使用未过滤的原小说列表，避免只清当前展示范围
    val guestPaths = if (novel) guestNovelPaths(account, originalNovels) else emptyList()
    deleteLocalHistoryTargets(account, novel, listOf(item), gate) {
        if (novel) {
            gate.clearNovelProgress(
                account = account,
                path = item.mPathWord.orEmpty(),
                guestPaths = guestPaths,
            )
        }
    }
}

/**
 * 批量删除核心：先校验整批账号归属，再复用单条目标清理流程。
 *
 * 原始小说列表来自本次唯一一次最新快照，整批小说只收集一次完整游客路径，
 * 并通过批量网关单次扫描清理进度，不再为每条记录重扫存储。
 */
internal fun deleteLocalHistoryRecordsCore(
    account: String,
    novel: Boolean,
    items: List<LocalHistoryItem>,
    originalNovels: List<LocalHistoryItem>,
    gate: LocalHistoryDeleteGate = DefaultLocalHistoryDeleteGate,
) {
    // 任一账号不匹配时整批拒绝，避免前面的条目已删除后才发现越权记录
    items.forEach { item ->
        require(item.mAccount == account) { "本机历史账号不匹配" }
    }
    if (items.isEmpty()) return
    // 游客完整路径只收集一次并供整批共享，未选择的游客路径仍参与旧前缀保护
    val guestPaths = if (novel) guestNovelPaths(account, originalNovels) else emptyList()
    deleteLocalHistoryTargets(account, novel, items, gate) {
        if (novel) {
            gate.clearNovelProgressBatch(
                account = account,
                paths = items.map { item -> item.mPathWord.orEmpty() },
                guestPaths = guestPaths,
            )
        }
    }
}
