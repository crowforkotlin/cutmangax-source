package com.crow.module_home.ui.viewmodel

import com.crow.base.tools.paging.PagingCacheScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

internal class PagingCacheScopeTest {
    @Test
    fun replaceCancelsOldTaskOfSameTag() {
        runBlocking {
            val parentJob = Job()
            val scope = PagingCacheScope(CoroutineScope(parentJob + Dispatchers.Unconfined))
            val first = scope.replace()
            val started = CompletableDeferred<Unit>()
            val oldTask =
                first.launch {
                    started.complete(Unit)
                    awaitCancellation()
                }
            started.await()
            val second = scope.replace()
            withTimeout(1000) { oldTask.join() }
            assertTrue(oldTask.isCancelled)
            assertNotSame(first, second)
            assertFalse(second.coroutineContext.job.isCancelled)
            val newTask = second.launch { awaitCancellation() }
            assertTrue(newTask.isActive)
            parentJob.cancel()
        }
    }

    @Test
    fun clearCancelsPreviousSessionAndAllowsSigningInAgain() =
        runBlocking {
            val parent = Job()
            try {
                val cache = PagingCacheScope(CoroutineScope(parent + Dispatchers.Unconfined))
                val task = cache.replace().launch { awaitCancellation() }
                cache.clear()
                cache.clear()
                withTimeout(1000) { task.join() }
                assertTrue(task.isCancelled)
                assertTrue(parent.isActive)
                assertTrue(
                    cache
                        .replace()
                        .coroutineContext.job.isActive,
                )
            } finally {
                parent.cancel()
            }
        }

    @Test
    fun parentCancelCancelsChildTasks() {
        runBlocking {
            val parentJob = Job()
            val parent = CoroutineScope(parentJob + Dispatchers.Unconfined)
            val comicScope = PagingCacheScope(parent)
            val novelScope = PagingCacheScope(parent)
            val comic = comicScope.replace()
            val novel = novelScope.replace()
            val comicTask = comic.launch { awaitCancellation() }
            val novelTask = novel.launch { awaitCancellation() }
            parentJob.cancel()
            withTimeout(1000) {
                comicTask.join()
                novelTask.join()
            }
            assertTrue(comicTask.isCancelled)
            assertTrue(novelTask.isCancelled)
            assertTrue(comic.coroutineContext.job.isCancelled)
            assertTrue(novel.coroutineContext.job.isCancelled)
        }
    }

    @Test
    fun replaceOneTagKeepsOtherTagTask() {
        runBlocking {
            val parentJob = Job()
            val parent = CoroutineScope(parentJob + Dispatchers.Unconfined)
            val comicScope = PagingCacheScope(parent)
            val novelScope = PagingCacheScope(parent)
            val oldComic = comicScope.replace()
            val novel = novelScope.replace()
            val oldComicTask = oldComic.launch { awaitCancellation() }
            val novelTask = novel.launch { awaitCancellation() }
            val newComic = comicScope.replace()
            withTimeout(1000) { oldComicTask.join() }
            assertTrue(oldComicTask.isCancelled)
            assertFalse(novelTask.isCancelled)
            assertTrue(novelTask.isActive)
            assertFalse(novel.coroutineContext.job.isCancelled)
            assertFalse(newComic.coroutineContext.job.isCancelled)
            parentJob.cancel()
        }
    }

    @Test
    fun replaceAnimeKeepsComicAndNovelTasks() {
        runBlocking {
            val parentJob = Job()
            val parent = CoroutineScope(parentJob + Dispatchers.Unconfined)
            val comicScope = PagingCacheScope(parent)
            val novelScope = PagingCacheScope(parent)
            val animeScope = PagingCacheScope(parent)
            val comicTask = comicScope.replace().launch { awaitCancellation() }
            val novelTask = novelScope.replace().launch { awaitCancellation() }
            val oldAnime = animeScope.replace()
            val oldAnimeTask = oldAnime.launch { awaitCancellation() }
            // 番剧换词只替换番剧标签的缓存作用域，漫画与小说任务应保持活跃
            val newAnime = animeScope.replace()
            withTimeout(1000) { oldAnimeTask.join() }
            assertTrue(oldAnimeTask.isCancelled)
            assertTrue(oldAnime.coroutineContext.job.isCancelled)
            assertFalse(comicTask.isCancelled)
            assertTrue(comicTask.isActive)
            assertFalse(novelTask.isCancelled)
            assertTrue(novelTask.isActive)
            assertFalse(newAnime.coroutineContext.job.isCancelled)
            val newAnimeTask = newAnime.launch { awaitCancellation() }
            assertTrue(newAnimeTask.isActive)
            parentJob.cancel()
        }
    }

    @Test
    fun replaceAfterParentCancelledCancelsNewTask() {
        runBlocking {
            val parentJob = Job()
            val parent = CoroutineScope(parentJob + Dispatchers.Unconfined)
            val scope = PagingCacheScope(parent)
            val first = scope.replace()
            val firstTask = first.launch { awaitCancellation() }
            parentJob.cancel()
            withTimeout(1000) { firstTask.join() }
            // 父作用域已取消后再替换，新子作用域仍挂在已取消的父任务下并立即取消
            val next = scope.replace()
            assertNotSame(first, next)
            assertTrue(firstTask.isCancelled)
            assertTrue(first.coroutineContext.job.isCancelled)
            assertTrue(next.coroutineContext.job.isCancelled)
            val nextTask = next.launch { awaitCancellation() }
            withTimeout(1000) { nextTask.join() }
            assertTrue(nextTask.isCancelled)
        }
    }
}
