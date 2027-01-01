package com.crow.module_book.ui.helper

import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_book.network.BookRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
                    val outcome =
                        runReadingSyncAttempts {
                            permits.withPermit {
                                // 账号与请求头在同一锁内取快照，避免切换账号时混用身份。
                                val headers = Prefs.copyHeaderForAccount(account) ?: return@withPermit ReadingSyncOutcome.KEEP
                                try {
                                    withTimeoutOrNull(15_000L) {
                                        val response: MangaXResultResp<*>? =
                                            if (novel) {
                                                repo.getNovelCatelogueByVolume(path, id, headers).firstOrNull()
                                            } else {
                                                repo.syncComicReadProgress(path, id, headers).firstOrNull()
                                            }
                                        readingSyncOutcome(response?.mCode, httpError = false, message = response?.mMessage.orEmpty())
                                    } ?: ReadingSyncOutcome.RETRY
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: retrofit2.HttpException) {
                                    readingSyncOutcome(e.code(), httpError = true)
                                } catch (_: Exception) {
                                    ReadingSyncOutcome.RETRY
                                }
                            }
                        }
                    if (outcome == ReadingSyncOutcome.SUCCESS || outcome == ReadingSyncOutcome.DISCARD) {
                        synchronized(this@ReadingSync) {
                            if (ownsReadingSync(running[key], owner, baseMMKV.getString(key, null), id)) {
                                baseMMKV.removeValueForKey(key)
                            }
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
