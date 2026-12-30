package com.crow.base.ui.viewmodel.mvi

import com.crow.base.ui.viewmodel.BaseViewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BaseMviViewModelTest {
    @Test
    fun replayedErrorShowsOnceAndLaterFailuresStillShow() {
        var count = 0
        val error = BaseViewState.Error()
        repeat(2) { error.showOnce { count++ } }
        BaseViewState.Error().showOnce { count++ }
        assertEquals(2, count)
    }

    @Test
    fun consumedEventsAreNotReplayedAndStateSurvives() =
        runBlocking {
            val vm = SampleViewModel()

            suspend fun request(id: Int) {
                vm.flowResult(flowOf(id), SampleIntent(id), Dispatchers.Unconfined) { SampleIntent(it) }
            }
            request(1)
            assertEquals(BaseViewState.Loading, vm.effects.first().mViewState)
            assertEquals(BaseViewState.Success, vm.effects.first().mViewState)
            assertEquals(BaseViewState.Success, vm.requestState.value?.state)
            request(2)
            assertEquals(2, vm.effects.first().payload)
        }

    private data class SampleIntent(
        val payload: Int = 0,
    ) : BaseMviIntent()

    private class SampleViewModel : BaseMviViewModel<SampleIntent>() {
        suspend fun collectPrepared(source: () -> kotlinx.coroutines.flow.Flow<Int>) {
            collectRequest(SampleIntent(), source) { SampleIntent(it) }
        }
    }

    @Test
    fun preparationFailurePublishesErrorAndCancellationDoesNot() =
        runBlocking {
            val vm = SampleViewModel()
            val states = mutableListOf<BaseViewState>()
            val collector = launch(Dispatchers.Unconfined) { vm.effects.collect { states.add(it.mViewState) } }
            vm.collectPrepared { error("prepare failed") }
            assertTrue(states[0] is BaseViewState.Loading)
            assertEquals("prepare failed", (states[1] as BaseViewState.Error).msg)
            states.clear()
            try {
                vm.collectPrepared { throw CancellationException("cancelled") }
                fail("Expected cancellation")
            } catch (_: CancellationException) {
                assertEquals(listOf(BaseViewState.Loading), states)
            } finally {
                collector.cancel()
            }
        }

    @Test
    fun cancellingCallerCancelsUpstreamFlowWithoutEmittingError() =
        runBlocking {
            val vm = SampleViewModel()
            val states = mutableListOf<BaseViewState>()
            val started = CompletableDeferred<Unit>()
            val upstreamCancelled = CompletableDeferred<Unit>()

            val collector =
                launch(Dispatchers.Unconfined) {
                    vm.effects.collect { states.add(it.mViewState) }
                }
            val caller =
                launch(Dispatchers.Unconfined) {
                    vm.flowResult(
                        flow =
                            flow<Int> {
                                started.complete(Unit)
                                try {
                                    awaitCancellation()
                                } finally {
                                    upstreamCancelled.complete(Unit)
                                }
                            },
                        intent = SampleIntent(),
                        context = Dispatchers.Unconfined,
                    ) { value -> SampleIntent(value) }
                }

            withTimeout(3_000) {
                started.await()
                caller.cancel()
                caller.join()
                upstreamCancelled.await()
            }
            collector.cancel()

            assertEquals(listOf(BaseViewState.Loading), states)
        }

    @Test
    fun emptyFlowThrowsAndEmitsErrorInsteadOfHanging() =
        runBlocking {
            val vm = SampleViewModel()
            val states = mutableListOf<BaseViewState>()
            val collector =
                launch(Dispatchers.Unconfined) {
                    vm.effects.collect { states.add(it.mViewState) }
                }

            try {
                withTimeout(3_000) {
                    vm.flowResult(
                        flow = emptyFlow<Int>(),
                        intent = SampleIntent(),
                        context = Dispatchers.Unconfined,
                    ) { value -> SampleIntent(value) }
                }
                fail("Expected NoSuchElementException")
            } catch (_: NoSuchElementException) {
                // 预期抛出异常结束等待
            } finally {
                collector.cancel()
            }

            assertEquals(2, states.size)
            assertTrue(states[0] is BaseViewState.Loading)
            assertTrue(states[1] is BaseViewState.Error)
        }

    @Test
    fun mapperFailureEmitsErrorAndPropagatesException() =
        runBlocking {
            val vm = SampleViewModel()
            val states = mutableListOf<BaseViewState>()
            val collector =
                launch(Dispatchers.Unconfined) {
                    vm.effects.collect { states.add(it.mViewState) }
                }

            try {
                withTimeout(3_000) {
                    vm.flowResult(
                        flow = flowOf(42),
                        intent = SampleIntent(),
                        context = Dispatchers.Unconfined,
                    ) {
                        error("decode failed")
                    }
                }
                fail("Expected IllegalStateException")
            } catch (expected: IllegalStateException) {
                assertEquals("decode failed", expected.message)
            } finally {
                collector.cancel()
            }

            assertEquals(2, states.size)
            assertTrue(states[0] is BaseViewState.Loading)
            assertTrue(states[1] is BaseViewState.Error)
            assertEquals("decode failed", (states[1] as BaseViewState.Error).msg)
        }

    @Test
    fun multiEmissionFlowReturnsFirstValueAndEmitsSuccess() =
        runBlocking {
            val vm = SampleViewModel()
            val states = mutableListOf<BaseViewState>()
            val collector =
                launch(Dispatchers.Unconfined) {
                    vm.effects.collect { states.add(it.mViewState) }
                }

            val value =
                withTimeout(3_000) {
                    vm.flowResult(
                        flow = flowOf(7, 8, 9),
                        intent = SampleIntent(),
                        context = Dispatchers.Unconfined,
                    ) { item -> SampleIntent(item) }
                }
            collector.cancel()

            assertEquals(7, value)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
        }
}
