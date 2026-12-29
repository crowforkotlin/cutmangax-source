package com.crow.module_home.ui.viewmodel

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
}
