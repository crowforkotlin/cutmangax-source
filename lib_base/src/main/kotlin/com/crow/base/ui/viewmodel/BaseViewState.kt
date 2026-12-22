package com.crow.base.ui.viewmodel

/**
 * ⦁  BaseViewState
 *
 * ⦁ 2024-11-06 22:12:45 周三 下午
 * @author crowforkotlin
 */
sealed class BaseViewState {
    // 用于预构建
    data object Default : BaseViewState()

    // 正在加载中
    data object Loading : BaseViewState()

    // 加载成功
    data object Success : BaseViewState()

    // 加载失败
    class Error(
        val code: Int = DEFAULT,
        val msg: String? = null,
    ) : BaseViewState() {
        private val messageConsumed =
            java.util.concurrent.atomic
                .AtomicBoolean()

        fun showOnce(show: () -> Unit) {
            if (messageConsumed.compareAndSet(false, true)) show()
        }

        companion object {
            const val DEFAULT = -1
            const val UNKNOW_HOST = -2
        }
    }
}

fun interface IViewStateCallBack {
    fun callback()
}

fun interface IViewStateErrorCallBack {
    fun callback(
        code: Int,
        msg: String?,
    )
}

fun interface IViewStateSuspendCallBack {
    suspend fun callback()
}

fun interface IViewStateErrorSuspendCallBack {
    suspend fun callback(
        code: Int,
        msg: String?,
    )
}

// 自定义error 可以抛出来结束流的运行
class ViewStateException(
    msg: String,
    throwable: Throwable? = null,
) : Exception(msg, throwable)

suspend inline fun BaseViewState.doOnLoadingInCoroutine(crossinline block: suspend () -> Unit): BaseViewState {
    if (this is BaseViewState.Loading) block()
    return this
}

suspend inline fun BaseViewState.doOnSuccessInCoroutine(crossinline block: suspend () -> Unit): BaseViewState {
    if (this is BaseViewState.Success) block()
    return this
}

suspend inline fun BaseViewState.doOnErrorInCoroutine(crossinline block: suspend (Int, String?) -> Unit): BaseViewState {
    if (this is BaseViewState.Error) block(code, msg)
    return this
}

inline fun BaseViewState.doOnLoadingInline(crossinline block: () -> Unit): BaseViewState {
    if (this is BaseViewState.Loading) block()
    return this
}

inline fun BaseViewState.doOnSuccessInline(crossinline block: () -> Unit): BaseViewState {
    if (this is BaseViewState.Success) block()
    return this
}

inline fun BaseViewState.doOnErrorInline(crossinline block: (Int, String?) -> Unit): BaseViewState {
    if (this is BaseViewState.Error) block(code, msg)
    return this
}

fun BaseViewState.doOnLoading(iViewStateCallBack: IViewStateCallBack): BaseViewState {
    if (this is BaseViewState.Loading) iViewStateCallBack.callback()
    return this
}

fun BaseViewState.doOnSuccess(iViewStateCallBack: IViewStateCallBack): BaseViewState {
    if (this is BaseViewState.Success) iViewStateCallBack.callback()
    return this
}

fun BaseViewState.doOnError(iViewStateErrorCallBack: IViewStateErrorCallBack): BaseViewState {
    if (this is BaseViewState.Error) iViewStateErrorCallBack.callback(code, msg)
    return this
}

suspend fun BaseViewState.doOnLoadingSuspend(iViewStateCallBack: IViewStateSuspendCallBack): BaseViewState {
    if (this is BaseViewState.Loading) iViewStateCallBack.callback()
    return this
}

suspend fun BaseViewState.doOnSuccessSuspend(iViewStateCallBack: IViewStateSuspendCallBack): BaseViewState {
    if (this is BaseViewState.Success) iViewStateCallBack.callback()
    return this
}

suspend fun BaseViewState.doOnErrorSuspend(iViewStateErrorCallBack: IViewStateErrorSuspendCallBack): BaseViewState {
    if (this is BaseViewState.Error) iViewStateErrorCallBack.callback(code, msg)
    return this
}
