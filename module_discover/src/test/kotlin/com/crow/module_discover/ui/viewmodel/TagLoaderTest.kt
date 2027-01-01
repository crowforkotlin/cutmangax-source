package com.crow.module_discover.ui.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class TagLoaderTest {
    @Test
    fun loadsAreIndependentAndFailureRequiresRetry() =
        runBlocking {
            withTimeout(5000) {
                val release = CompletableDeferred<Unit>()
                var calls = 0
                val comic =
                    TagLoader(this) {
                        calls++
                        flow {
                            release.await()
                            emit(if (calls == 1) null else "comic")
                        }.first()
                    }
                val novel = TagLoader(this) { "novel" }
                comic.load()
                comic.load()
                novel.load()
                yield()
                assertEquals(TagStatus.Loading, comic.state.status)
                release.complete(Unit)
                while (comic.state.status == TagStatus.Loading) yield()
                assertEquals(TagStatus.Failed, comic.state.status)
                comic.load()
                assertEquals(1, calls)
                comic.load(retry = true)
                while (comic.state.status == TagStatus.Loading) yield()
                assertEquals("comic", comic.state.value)
                comic.load()
                assertEquals(2, calls)
                assertEquals("novel", novel.state.value)
            }
        }

    @Test
    fun cancellationReturnsToIdle() =
        runBlocking {
            withTimeout(5000) {
                val scope = CoroutineScope(Job(coroutineContext[Job]))
                val entered = CompletableDeferred<Unit>()
                val loader =
                    TagLoader<String>(scope) {
                        entered.complete(Unit)
                        CompletableDeferred<Unit>().await()
                        "unused"
                    }
                loader.load()
                entered.await()
                scope.cancel()
                while (loader.state.status == TagStatus.Loading) yield()
                assertEquals(TagStatus.Idle, loader.state.status)
            }
        }
}
