package com.crow.base.tools.extensions

import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.crow.base.BuildConfig
import com.crow.base.application.AppMessage
import com.crow.base.ui.viewmodel.ViewStateException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.onClosed
import kotlinx.coroutines.channels.onFailure
import kotlinx.coroutines.channels.onSuccess
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.IOException
import java.net.UnknownHostException

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/java/cn/barry/base/network
 * @Time: 2022/5/1 13:54
 * @Author: CrowForKotlin
 * @Description: Flow扩展
 * @formatter:off
 **************************/
internal fun <R> ProducerScope<R>.callEnqueueFlow(call: Call<R>) {
    call.enqueue(
        object : Callback<R> {
            override fun onResponse(
                call: Call<R>,
                response: Response<R>,
            ) {
                processing(response)
            }

            override fun onFailure(
                call: Call<R>,
                t: Throwable,
            ) {
                if (t is CancellationException || call.isCanceled) {
                    cancel(t as? CancellationException ?: CancellationException("Call cancelled", t))
                    return
                }
                if (BuildConfig.DEBUG) t.stackTraceToString().error()
                if (t is UnknownHostException) {
                    close(ViewStateException(AppMessage.DNS(), t))
                    return
                }
                close(t)
            }
        },
    )
}

// 同步请求
internal fun <R> ProducerScope<R>.callFlow(call: Call<R>) {
    runCatching {
        processing(call.execute())
    }.onFailure {
        if (it is CancellationException) cancel(it) else close(it)
    }
}

internal fun responseFailure(
    code: Int,
    hasBody: Boolean,
    rateLimit: () -> String,
): IOException? =
    when {
        code == 403 -> IOException(rateLimit())
        code !in 200..299 || code == 204 || !hasBody -> IOException("HTTP status code: $code")
        else -> null
    }

internal fun <R> ProducerScope<R>.processing(response: Response<R>) {
    val body = response.body()
    val failure = responseFailure(response.code(), body != null) { AppMessage.RATE_LIMIT() }
    if (failure != null) {
        response.errorBody()?.close()
        close(failure)
        return
    }
    trySendBlocking(requireNotNull(body))
        .onSuccess { close() }
        .onClosed { cancel(CancellationException(it?.localizedMessage, it)) }
        .onFailure { cancel(CancellationException(it?.localizedMessage, it)) }
}

suspend fun <T> Flow<T?>.onNotnull(notNull: suspend (T) -> Unit) {
    collect { if (it != null) notNull(it) }
}

suspend inline fun <T> Flow<T>.toDataNullable(): T? {
    var data: T? = null
    collect {
        data = it
    }
    return data
}

fun interface IBaseFlowCollectLifecycle<T> {
    suspend fun onCollect(value: T)
}

fun <T> Flow<T>.onCollect(
    fragment: Fragment,
    lifecycleState: Lifecycle.State = Lifecycle.State.STARTED,
    iBaseFlowCollectLifecycle: IBaseFlowCollectLifecycle<T>,
) {
    fragment.repeatOnLifecycle(lifecycleState) { collect { iBaseFlowCollectLifecycle.onCollect(it) } }
}

fun <T> Flow<T>.onCollect(
    activity: AppCompatActivity,
    lifecycleState: Lifecycle.State = Lifecycle.State.STARTED,
    iBaseFlowCollectLifecycle: IBaseFlowCollectLifecycle<T>,
) {
    activity.repeatOnLifecycle(lifecycleState) { collect { iBaseFlowCollectLifecycle.onCollect(it) } }
}
