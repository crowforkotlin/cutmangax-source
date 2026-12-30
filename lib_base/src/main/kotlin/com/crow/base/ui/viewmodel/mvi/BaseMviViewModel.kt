@file:Suppress("PropertyName")

package com.crow.base.ui.viewmodel.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.logger
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.BaseViewState.Error
import com.crow.base.ui.viewmodel.BaseViewState.Loading
import com.crow.base.ui.viewmodel.BaseViewState.Success
import com.crow.base.ui.viewmodel.ViewStateException
import com.orhanobut.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * MVI 视图模型基类，统一把数据流包装为 `Loading -> Success / Error` 意图事件发往界面层。
 */
abstract class BaseMviViewModel<I : BaseMviIntent> : ViewModel() {
    // 登录意图可能带密码，长期状态只保留操作类型和执行状态。
    data class RequestState(
        val operation: Class<out BaseMviIntent>,
        val state: BaseViewState,
    )

    private val current = MutableStateFlow<RequestState?>(null)
    val requestState = current.asStateFlow()

    // 每个页面由一个消费者处理提示和导航，重建后只能读取尚未消费的事件。
    private val events = Channel<I>(Channel.BUFFERED)
    val effects = events.receiveAsFlow()

    open fun dispatcher(intent: I) { }

    open fun dispatcher(
        intent: I,
        onEndAction: () -> Unit,
    ) { }

    fun input(intent: I) = dispatcher(intent)

    fun input(
        intent: I,
        onEndAction: () -> Unit,
    ) = dispatcher(intent, onEndAction)

    suspend fun output(baseMviSuspendResult: BaseMviSuspendResult<I>) {
        effects.collect { baseMviSuspendResult.onResult(it) }
    }

    /** 订阅 [flow] 并将加载、成功与异常状态写入 [intent] 后发射到页面事件流。 */
    fun <T> flowResult(
        intent: I,
        flow: Flow<T>,
        result: BaseMviFlowResult<I, T>,
    ) {
        viewModelScope.launch {
            collectRequest(intent, { flow }, result)
        }
    }

    /** 在调用方作用域中准备并收集请求，取消后不再发布状态或处理结果。 */
    protected suspend fun <T> collectRequest(
        intent: I,
        source: () -> Flow<T>,
        result: BaseMviFlowResult<I, T>,
    ) {
        val context = currentCoroutineContext()
        flow { emitAll(source()) }
            .onStart {
                context.ensureActive()
                publish(intent.also { it.mViewState = Loading })
            }.catch { catch ->
                if (catch is CancellationException) throw catch
                context.ensureActive()
                publish(
                    intent.also {
                        it.mViewState =
                            Error(
                                if (catch is ViewStateException) Error.UNKNOW_HOST else Error.DEFAULT,
                                msg = catch.message,
                            )
                    },
                )
            }.collect {
                context.ensureActive()
                runCatching {
                    publish(result.onResult(it).also { event -> event.mViewState = Success })
                }.onFailure { cause ->
                    if (cause is CancellationException) throw cause
                    context.ensureActive()
                    publish(intent.also { it.mViewState = Error(Error.DEFAULT, msg = cause.message) })
                }
            }
    }

    /**
     * 在调用方协程作用域内获取 [flow] 的单次结果并同步驱动 [intent] 状态。
     *
     * 直接跟随调用方结构化取消，避免分页或切章取消后后台协程继续发射过期状态；
     * 空流与 [result] 转换异常统一转为异常抛出并补发 [Error] 状态，防止调用方无限挂起。
     */
    suspend fun <T> flowResult(
        flow: Flow<T>,
        intent: I? = null,
        context: CoroutineContext = Dispatchers.Main,
        result: BaseMviFlowResult<I, T>,
    ): T =
        withContext(context) {
            trySendIntent(intent, Loading)
            var hasValue = false
            var firstValue: T? = null
            try {
                flow.take(1).collect { value ->
                    firstValue = value
                    hasValue = true
                    if (intent != null) {
                        publish(result.onResult(value).also { event -> event.mViewState = Success })
                    }
                }
                if (!hasValue) {
                    throw NoSuchElementException("Flow completed without emitting a value")
                }
                @Suppress("UNCHECKED_CAST")
                firstValue as T
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (cause: Throwable) {
                val code = if (cause is ViewStateException) Error.UNKNOW_HOST else Error.DEFAULT
                trySendIntent(intent, Error(code, cause.message))
                throw cause
            }
        }

    private suspend inline fun trySendIntent(
        intent: I?,
        state: BaseViewState,
        endLogic: () -> Unit = {},
    ): I? {
        if (intent != null) {
            intent.mViewState = state
            publish(intent)
        }
        endLogic()
        return intent
    }

    private suspend fun publish(result: I) {
        @Suppress("UNCHECKED_CAST")
        val snapshot = result.snapshot() as I
        current.value = RequestState(snapshot.javaClass, snapshot.mViewState)
        events.send(snapshot)
    }

    inline fun launchJob(
        context: CoroutineContext = EmptyCoroutineContext,
        start: CoroutineStart = CoroutineStart.DEFAULT,
        coroutineExceptionHandler: CoroutineExceptionHandler =
            CoroutineExceptionHandler { _, catch ->
                logger("BaseMviViewModel Catch : ${catch.stackTraceToString()}", Logger.ERROR)
            },
        crossinline block: suspend CoroutineScope.() -> Unit,
    ): Job = viewModelScope.launch(context + coroutineExceptionHandler, start) { block() }
}
