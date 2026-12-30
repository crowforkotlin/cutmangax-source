package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 测试用本机记录构造，字段默认值只用于隔离各安全边界。 */
private fun testItem(
    uuid: String,
    account: String = "user-a",
    name: String = "Book $uuid",
    chapter: String = "Chapter 1",
    page: Int = 1,
    updatedAt: Long = 100L,
    path: String? = "path-$uuid",
): LocalHistoryItem =
    LocalHistoryItem(
        mUuid = uuid,
        mName = name,
        mChapterName = chapter,
        mPage = page,
        mUpdatedAt = updatedAt,
        mPathWord = path,
        mAccount = account,
    )

/** 记录存储调用顺序的测试网关，不接触真实同步、进度或数据库。 */
private class RecordingDeleteGate : LocalHistoryDeleteGate {
    val calls = mutableListOf<String>()
    val guestPathCalls = mutableListOf<List<String>>()

    override fun clearSyncBook(
        account: String,
        novel: Boolean,
        path: String,
    ) {
        calls += "sync:$account:$novel:$path"
    }

    override fun clearNovelProgress(
        account: String,
        path: String,
        guestPaths: List<String>,
    ) {
        calls += "progress:$account:$path"
        guestPathCalls += guestPaths
    }

    override fun clearNovelProgressBatch(
        account: String,
        paths: List<String>,
        guestPaths: List<String>,
    ) {
        calls += "progress-batch:$account:${paths.joinToString(",")}"
        guestPathCalls += guestPaths
    }

    override fun deleteComic(
        account: String,
        uuid: String,
    ) {
        calls += "comic:$account:$uuid"
    }

    override fun deleteChapters(
        account: String,
        uuid: String,
        comic: Boolean,
    ) {
        calls += "chapters:$account:$uuid:$comic"
    }
}

class LocalHistoryBatchTest {
    @Test
    fun batchSelectionOnlyTouchesCurrentCandidates() {
        val first = testItem("a")
        val second = testItem("b")
        val state = LocalHistoryBatchState(account = "user-a", novel = false, items = listOf(first, second))
        assertFalse(state.allSelected)
        assertEquals(0, state.selectedCount)

        val selected = state.toggleSelection(localHistoryDeleteKey(first, false))
        assertEquals(1, selected.selectedCount)
        assertEquals(setOf(localHistoryDeleteKey(first, false)), selected.selectedKeys)
        assertFalse(selected.allSelected)

        // 其它账号、另一分类与不存在的稳定标识都不能进入选择集合
        val ignoredAccount = selected.toggleSelection(LocalHistoryDeleteKey("user-b", false, "a"))
        val ignoredCategory = selected.toggleSelection(LocalHistoryDeleteKey("user-a", true, "a"))
        val ignoredMissing = selected.toggleSelection(LocalHistoryDeleteKey("user-a", false, "missing"))
        assertEquals(1, ignoredAccount.selectedCount)
        assertEquals(1, ignoredCategory.selectedCount)
        assertEquals(1, ignoredMissing.selectedCount)

        val all = selected.selectAll(true)
        assertTrue(all.allSelected)
        assertEquals(
            setOf(localHistoryDeleteKey(first, false), localHistoryDeleteKey(second, false)),
            all.selectedKeys,
        )

        val none = all.selectAll(false)
        assertFalse(none.allSelected)
        assertEquals(0, none.selectedCount)
    }

    @Test
    fun batchCandidatesFilterByAccountCategoryAndHiddenKey() {
        val comic = testItem("comic-a", account = "user-a")
        val foreignComic = testItem("comic-other", account = "user-b")
        val novel = testItem("novel-a", account = "user-a")
        val snapshot = LocalHistorySnapshot(mComics = listOf(comic, foreignComic), mNovels = listOf(novel))

        assertEquals(listOf(comic), localHistoryBatchCandidates(snapshot, "user-a", novel = false))
        assertEquals(listOf(novel), localHistoryBatchCandidates(snapshot, "user-a", novel = true))
        assertTrue(localHistoryBatchCandidates(null, "user-a", novel = false).isEmpty())

        val hidden =
            localHistoryBatchCandidates(
                snapshot = snapshot,
                account = "user-a",
                novel = false,
                hiddenKey = LocalHistoryDeleteKey("user-a", false, "comic-a"),
            )
        assertTrue(hidden.isEmpty())

        // 隐藏键属于另一分类或另一账号时不应影响当前候选
        val otherCategoryHidden =
            localHistoryBatchCandidates(
                snapshot = snapshot,
                account = "user-a",
                novel = false,
                hiddenKey = LocalHistoryDeleteKey("user-a", true, "comic-a"),
            )
        val otherAccountHidden =
            localHistoryBatchCandidates(
                snapshot = snapshot,
                account = "user-a",
                novel = false,
                hiddenKey = LocalHistoryDeleteKey("user-b", false, "comic-a"),
            )
        assertEquals(listOf(comic), otherCategoryHidden)
        assertEquals(listOf(comic), otherAccountHidden)
    }

    @Test
    fun validateBatchRejectsAccountEmptySelectionAndReadFailure() {
        val item = testItem("a")
        val state =
            LocalHistoryBatchState(
                account = "user-a",
                novel = false,
                items = listOf(item),
                selectedKeys = setOf(localHistoryDeleteKey(item, false)),
            )
        val latest = LocalHistorySnapshot(mComics = listOf(item), mNovels = emptyList())

        assertTrue(validateLocalHistoryBatchDelete("user-a", state, latest) is LocalHistoryBatchValidation.Valid)
        assertTrue(validateLocalHistoryBatchDelete("user-b", state, latest) is LocalHistoryBatchValidation.Invalid)
        val emptySelection =
            validateLocalHistoryBatchDelete("user-a", state.copy(selectedKeys = emptySet()), latest)
        assertTrue(emptySelection is LocalHistoryBatchValidation.Invalid)
        assertTrue(validateLocalHistoryBatchDelete("user-a", state, null) is LocalHistoryBatchValidation.Invalid)
    }

    @Test
    fun validateBatchAbortsWholeBatchWhenRecordsChange() {
        val selected = testItem("a", page = 2)
        val other = testItem("b")
        val state =
            LocalHistoryBatchState(
                account = "user-a",
                novel = false,
                items = listOf(selected, other),
                selectedKeys = setOf(localHistoryDeleteKey(selected, false)),
            )
        val latest = LocalHistorySnapshot(mComics = listOf(selected, other), mNovels = emptyList())

        assertTrue(validateLocalHistoryBatchDelete("user-a", state, latest) is LocalHistoryBatchValidation.Valid)

        // 选中记录进度变化
        val changed = latest.copy(mComics = listOf(selected.copy(mPage = 3), other))
        assertTrue(validateLocalHistoryBatchDelete("user-a", state, changed) is LocalHistoryBatchValidation.Invalid)

        // 选中记录被移除或新增
        val missing = latest.copy(mComics = listOf(other))
        val added = latest.copy(mComics = listOf(selected, other, testItem("c")))
        assertTrue(validateLocalHistoryBatchDelete("user-a", state, missing) is LocalHistoryBatchValidation.Invalid)
        assertTrue(validateLocalHistoryBatchDelete("user-a", state, added) is LocalHistoryBatchValidation.Invalid)

        // 未选记录变化同样按“变化整批中止”处理
        val unselectedChanged = latest.copy(mComics = listOf(selected, other.copy(mUpdatedAt = 999L)))
        assertTrue(
            validateLocalHistoryBatchDelete("user-a", state, unselectedChanged) is LocalHistoryBatchValidation.Invalid,
        )

        // 同分类存在重复稳定标识时拒绝删除
        val duplicatedState =
            LocalHistoryBatchState(
                account = "user-a",
                novel = false,
                items = listOf(selected, selected.copy(mName = "duplicate")),
                selectedKeys = setOf(localHistoryDeleteKey(selected, false)),
            )
        val duplicatedLatest =
            LocalHistorySnapshot(
                mComics = listOf(selected, selected.copy(mName = "duplicate")),
                mNovels = emptyList(),
            )
        val duplicated = validateLocalHistoryBatchDelete("user-a", duplicatedState, duplicatedLatest)
        assertTrue(duplicated is LocalHistoryBatchValidation.Invalid)
    }

    @Test
    fun validateBatchIsolatesCategoryAndOtherAccountWithSameId() {
        val own = testItem("same", account = "user-a")
        val foreign = testItem("same", account = "user-b")
        val state =
            LocalHistoryBatchState(
                account = "user-a",
                novel = false,
                items = listOf(own),
                selectedKeys = setOf(localHistoryDeleteKey(own, false)),
            )

        // 分类错位时不能把同一本书从另一分类删除
        val wrongCategory = LocalHistorySnapshot(mComics = emptyList(), mNovels = listOf(own))
        assertTrue(
            validateLocalHistoryBatchDelete("user-a", state, wrongCategory) is LocalHistoryBatchValidation.Invalid,
        )

        // 跨账号同 UUID 的候选键不能通过
        val validLatest = LocalHistorySnapshot(mComics = listOf(own, foreign), mNovels = emptyList())
        val foreignKeyState =
            state.copy(selectedKeys = setOf(LocalHistoryDeleteKey("user-b", false, "same")))
        val foreignKey = validateLocalHistoryBatchDelete("user-a", foreignKeyState, validLatest)
        assertTrue(foreignKey is LocalHistoryBatchValidation.Invalid)

        // 另一账号存在同 UUID 时不影响当前账号校验，但返回的待删条目只有自己的记录
        val validation = validateLocalHistoryBatchDelete("user-a", state, validLatest)
        assertTrue(validation is LocalHistoryBatchValidation.Valid)
        assertEquals(listOf(own), (validation as LocalHistoryBatchValidation.Valid).items)
    }

    @Test
    fun removeBatchItemsKeepsOtherAccountAndCategory() {
        val own = testItem("same", account = "user-a")
        val foreign = testItem("same", account = "user-b")
        val other = testItem("other", account = "user-a")
        val novel = testItem("same", account = "user-a")
        val snapshot =
            LocalHistorySnapshot(
                mComics = listOf(own, foreign, other),
                mNovels = listOf(novel),
            )

        val updated = snapshot.removeLocalHistoryItems(listOf(own), novel = false)
        assertEquals(listOf(foreign, other), updated.mComics)
        assertEquals(listOf(novel), updated.mNovels)
        assertEquals(listOf(own, foreign, other), snapshot.mComics)
        assertEquals(snapshot, snapshot.removeLocalHistoryItems(emptyList(), novel = false))
    }

    @Test
    fun guestNovelPathsOnlyUsesUnfilteredGuestNovelList() {
        val first = testItem("book-a", account = "", path = "path-a")
        val second = testItem("book-b", account = "", path = null)
        val third = testItem("book-c", account = "", path = "path-c")
        val novels = listOf(first, second, third)

        assertEquals(listOf("path-a", "path-c"), guestNovelPaths("", novels))
        assertTrue(guestNovelPaths("user-a", novels).isEmpty())
    }

    @Test
    fun deleteCoreNovelClearsSyncAndGuestProgressOnlyForTarget() {
        val gate = RecordingDeleteGate()
        val target = testItem("book-a", account = "", path = "path-a")
        val other = testItem("book-b", account = "", path = "path-b")

        deleteLocalHistoryRecordCore(
            account = "",
            item = target,
            novel = true,
            originalNovels = listOf(target, other),
            gate = gate,
        )

        assertEquals(
            listOf(
                "sync::true:path-a",
                "progress::path-a",
                "chapters::book-a:false",
            ),
            gate.calls,
        )
        assertEquals(listOf(listOf("path-a", "path-b")), gate.guestPathCalls)
    }

    @Test
    fun deleteCoreComicClearsPagesAndChaptersWithoutNovelProgress() {
        val gate = RecordingDeleteGate()
        val target = testItem("comic-a", account = "user-a", path = "path-a")
        val novel = testItem("book-a", account = "user-a", path = "path-novel")

        deleteLocalHistoryRecordCore(
            account = "user-a",
            item = target,
            novel = false,
            originalNovels = listOf(novel),
            gate = gate,
        )

        assertEquals(
            listOf(
                "sync:user-a:false:path-a",
                "comic:user-a:comic-a",
                "chapters:user-a:comic-a:true",
            ),
            gate.calls,
        )
        assertTrue(gate.guestPathCalls.isEmpty())
    }

    @Test
    fun deleteBatchCoreReusesSingleCoreAndSharesGuestPaths() {
        val gate = RecordingDeleteGate()
        val first = testItem("book-a", account = "", path = "path-a")
        val second = testItem("book-b", account = "", path = "path-b")
        val kept = testItem("book-c", account = "", path = "path-c")

        deleteLocalHistoryRecordsCore(
            account = "",
            novel = true,
            items = listOf(first, second),
            originalNovels = listOf(first, second, kept),
            gate = gate,
        )

        assertEquals(
            listOf(
                "sync::true:path-a",
                "sync::true:path-b",
                "progress-batch::path-a,path-b",
                "chapters::book-a:false",
                "chapters::book-b:false",
            ),
            gate.calls,
        )
        assertEquals(listOf(listOf("path-a", "path-b", "path-c")), gate.guestPathCalls)
        assertFalse(gate.calls.any { call -> call.contains("book-c") })
    }

    @Test
    fun deleteBatchValidatesAllAccountsBeforeTouchingStorage() {
        val gate = RecordingDeleteGate()
        val own = testItem("book-a", account = "user-a", path = "path-a")
        val foreign = testItem("book-b", account = "user-b", path = "path-b")
        var rejected = false
        try {
            deleteLocalHistoryRecordsCore(
                account = "user-a",
                novel = true,
                items = listOf(own, foreign),
                originalNovels = listOf(own, foreign),
                gate = gate,
            )
        } catch (_: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
        assertTrue(gate.calls.isEmpty())
        assertTrue(gate.guestPathCalls.isEmpty())
    }

    @Test
    fun deleteCoreRejectsMismatchedAccountWithoutTouchingStorage() {
        val gate = RecordingDeleteGate()
        val foreign = testItem("book-a", account = "user-b", path = "path-a")
        var rejected = false
        try {
            deleteLocalHistoryRecordCore(
                account = "user-a",
                item = foreign,
                novel = true,
                originalNovels = listOf(foreign),
                gate = gate,
            )
        } catch (_: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
        assertTrue(gate.calls.isEmpty())
    }

    @Test
    fun singleUndoCommitStillRequiresAccountAndUnchangedRecord() {
        val item = testItem("a")
        val snapshot = LocalHistorySnapshot(mComics = listOf(item), mNovels = emptyList())

        assertTrue(canCommitLocalHistoryDelete("user-a", item, false, snapshot))
        assertFalse(canCommitLocalHistoryDelete("user-b", item, false, snapshot))
        assertFalse(canCommitLocalHistoryDelete("user-a", item.copy(mPage = 4), false, snapshot))
        assertFalse(canCommitLocalHistoryDelete("user-a", item, true, snapshot))
    }
}
