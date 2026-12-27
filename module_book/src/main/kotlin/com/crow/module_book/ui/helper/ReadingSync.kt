package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.network.BookRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import com.crow.mangax.model.MangaXPreferencesConfig as Prefs

/** 每个账号、作品只保留最近一次阅读。MMKV 不保存登录凭据。 */
object ReadingSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val permits = Semaphore(2)
    private val running = mutableMapOf<String, Job>()

    private fun prefix(
        account: String,
        novel: Boolean,
    ) = "READ-SYNC:" + account.length + ":" + account + if (novel) ":N:" else ":C:"

    @Synchronized
    fun submit(
        repo: BookRepository,
        path: String,
        id: String,
        novel: Boolean,
    ) {
        val account = Prefs.mCopyName
        if (account.isBlank() || Prefs.mCopyToken.isBlank() || path.isBlank() || id.isBlank()) return
        val key = prefix(account, novel) + path
        if (running[key]?.isActive == true && baseMMKV.getString(key, null) == id) return
        running.remove(key)?.cancel()
        baseMMKV.putString(key, id)
        start(repo, account, novel, key, path, id)
    }

    @Synchronized
    fun supersedeNovel(path: String) {
        val key = prefix(Prefs.mCopyName, true) + path
        running.remove(key)?.cancel()
        baseMMKV.removeValueForKey(key)
    }

    /** 历史页删除单条本机记录时调用：撤掉这本书还没传完的同步任务。 */
    @Synchronized
    fun clearBook(
        account: String,
        novel: Boolean,
        path: String,
    ) {
        if (path.isBlank()) return
        val key = prefix(account, novel) + path
        running.remove(key)?.cancel()
        baseMMKV.removeValueForKey(key)
    }

    @Synchronized
    fun clear(
        account: String,
        novel: Boolean,
    ) {
        val start = prefix(account, novel)
        baseMMKV.allKeys()?.filter { it.startsWith(start) }?.forEach {
            running.remove(it)?.cancel()
            baseMMKV.removeValueForKey(it)
        }
    }

    fun retryPending(repo: BookRepository) {
        val account = Prefs.mCopyName
        if (account.isBlank() || Prefs.mCopyToken.isBlank()) return
        scope.launch {
            val keys = baseMMKV.allKeys() ?: return@launch
            for (novel in listOf(false, true)) {
                val prefix = prefix(account, novel)
                for (key in keys) {
                    if (!key.startsWith(prefix)) continue
                    synchronized(this@ReadingSync) {
                        val id = baseMMKV.getString(key, null)
                        if (!id.isNullOrBlank() && key !in running) {
                            start(repo, account, novel, key, key.removePrefix(prefix), id)
                        }
                    }
                }
            }
        }
    }

    // 调用方持锁。旧任务退出时不得清除同一本书的新进度。
    private fun start(
        repo: BookRepository,
        account: String,
        novel: Boolean,
        key: String,
        path: String,
        id: String,
    ) {
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                val owner = coroutineContext[Job]
                try {
                    for (wait in listOf(0L, 2_000L, 8_000L)) {
                        delay(wait)
                        val code =
                            permits.withPermit {
                                if (Prefs.mCopyName != account || Prefs.mCopyToken.isBlank()) return@launch
                                try {
                                    withTimeoutOrNull(15_000L) {
                                        if (novel) {
                                            repo.getNovelCatelogueByVolume(path, id).firstOrNull()?.mCode
                                        } else {
                                            repo.syncComicReadProgress(path, id).firstOrNull()?.mCode
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: retrofit2.HttpException) {
                                    e.code()
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        if (code != null && code !in 500..599 && code != 429 && code != 408) {
                            synchronized(this@ReadingSync) {
                                if (running[key] === owner && baseMMKV.getString(key, null) == id) {
                                    baseMMKV.removeValueForKey(key)
                                }
                            }
                            return@launch
                        }
                    }
                } finally {
                    synchronized(this@ReadingSync) {
                        if (running[key] === owner) running.remove(key)
                    }
                }
            }
        running[key] = job
        job.start()
    }
}
