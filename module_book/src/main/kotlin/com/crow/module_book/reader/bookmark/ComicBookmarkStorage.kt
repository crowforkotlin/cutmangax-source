package com.crow.module_book.reader.bookmark

import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface ComicBookmarkLoadResult {
    data class Success(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkLoadResult

    object Corrupted : ComicBookmarkLoadResult

    object Failed : ComicBookmarkLoadResult
}

internal sealed interface ComicBookmarkMutation {
    data class Add(
        val bookmark: ComicBookmark,
    ) : ComicBookmarkMutation

    data class Delete(
        val bookmark: ComicBookmark,
    ) : ComicBookmarkMutation
}

internal sealed interface ComicBookmarkWriteResult {
    data class Added(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkWriteResult

    data class Deleted(
        val bookmarks: List<ComicBookmark>,
    ) : ComicBookmarkWriteResult

    object Duplicate : ComicBookmarkWriteResult

    object Corrupted : ComicBookmarkWriteResult

    object Failed : ComicBookmarkWriteResult

    object AccountChanged : ComicBookmarkWriteResult
}

/**
 * 书签本地读写统一入口。
 *
 * 仅在用户打开列表或增删书签时按需调用，不在翻页回调中触碰存储；
 * 串行锁覆盖读改写全过程，避免并发增删互相覆盖；写失败由调用方提示并保留旧值。
 */
internal object ComicBookmarkStorage {
    private val mutex = Mutex()

    private sealed interface ReadResult {
        data class Success(
            val bookmarks: List<ComicBookmark>,
        ) : ReadResult

        object Corrupted : ReadResult

        object Failed : ReadResult
    }

    suspend fun load(key: String): ComicBookmarkLoadResult =
        mutex.withLock {
            when (val read = read(key)) {
                ReadResult.Failed -> ComicBookmarkLoadResult.Failed
                ReadResult.Corrupted -> ComicBookmarkLoadResult.Corrupted
                is ReadResult.Success -> ComicBookmarkLoadResult.Success(read.bookmarks)
            }
        }

    /**
     * 增删书签共用修改入口：锁内重新读取并解码，损坏内容拒绝覆盖，
     * 内容变化时才编码写回；取消异常继续上抛，避免被当作写失败吞掉。
     */
    suspend fun mutate(
        key: String,
        account: ComicBookmarkAccountSnapshot,
        mutation: ComicBookmarkMutation,
    ): ComicBookmarkWriteResult =
        mutex.withLock {
            if (!account.isCurrent()) return@withLock ComicBookmarkWriteResult.AccountChanged
            val existing =
                when (val read = read(key)) {
                    ReadResult.Failed -> return@withLock ComicBookmarkWriteResult.Failed
                    ReadResult.Corrupted -> return@withLock ComicBookmarkWriteResult.Corrupted
                    is ReadResult.Success -> read.bookmarks
                }
            val updated =
                when (mutation) {
                    is ComicBookmarkMutation.Add ->
                        when (val added = addComicBookmark(existing, mutation.bookmark)) {
                            ComicBookmarkAddResult.Invalid -> return@withLock ComicBookmarkWriteResult.Failed
                            is ComicBookmarkAddResult.Duplicate -> return@withLock ComicBookmarkWriteResult.Duplicate
                            is ComicBookmarkAddResult.Added -> added.bookmarks
                        }
                    is ComicBookmarkMutation.Delete -> removeComicBookmark(existing, mutation.bookmark)
                }
            val success =
                when (mutation) {
                    is ComicBookmarkMutation.Add -> ComicBookmarkWriteResult.Added(updated)
                    is ComicBookmarkMutation.Delete -> ComicBookmarkWriteResult.Deleted(updated)
                }
            // 存储中已无该位置时不重写既有数据。
            if (updated.size == existing.size) return@withLock success
            // 实际写入前再次核对实时账号，避免锁内读取后账号切换造成串写。
            if (!account.isCurrent()) return@withLock ComicBookmarkWriteResult.AccountChanged
            if (persist(key, updated)) success else ComicBookmarkWriteResult.Failed
        }

    private fun ComicBookmarkAccountSnapshot.isCurrent(): Boolean = readerAccount == MangaXPreferencesConfig.mCopyName

    private fun read(key: String): ReadResult {
        val raw =
            try {
                baseMMKV.decodeString(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return ReadResult.Failed
            }
        return when (val decoded = decodeComicBookmarks(raw)) {
            ComicBookmarkDecodeResult.Empty -> ReadResult.Success(emptyList())
            is ComicBookmarkDecodeResult.Success -> ReadResult.Success(decoded.bookmarks)
            ComicBookmarkDecodeResult.Corrupted -> ReadResult.Corrupted
        }
    }

    private fun persist(
        key: String,
        bookmarks: List<ComicBookmark>,
    ): Boolean =
        try {
            baseMMKV.encode(key, encodeComicBookmarks(bookmarks)) == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
}
