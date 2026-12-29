package com.crow.module_book.reader.canvas

import java.io.EOFException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException

private const val MAX_CAUSE_DEPTH = 8

/**
 * 失败状态只保留轻量分类，不持有原始异常或链接，便于 UI 使用统一短文案。
 */
internal enum class ComicImageFailure {
    TIMEOUT,
    NETWORK,
    IMAGE_UNREADABLE,
    LOCAL_FILE_ERROR,
    REPAIR_RESTRICTED,
    REPAIR_FAILED,
}

/**
 * 只有原始绝对路径才允许手动补页；file/content 与网络地址都走普通重试。
 */
internal fun canRepairComicPage(rawUrl: String): Boolean = rawUrl.startsWith("/")

/**
 * 把加载异常映射为轻量分类；单次有界遍历异常链，取消异常原样抛出，绝不被归类为失败状态。
 */
internal fun classifyComicImageFailure(
    rawUrl: String,
    throwable: Throwable?,
    canDownload: Boolean,
    repairAttempted: Boolean = false,
): ComicImageFailure {
    val remoteFailure = classifyRemoteComicImageFailure(throwable)
    if (canRepairComicPage(rawUrl)) {
        if (!canDownload) return ComicImageFailure.REPAIR_RESTRICTED
        return if (repairAttempted) ComicImageFailure.REPAIR_FAILED else ComicImageFailure.LOCAL_FILE_ERROR
    }
    if (isLocalComicImagePath(rawUrl)) {
        return ComicImageFailure.LOCAL_FILE_ERROR
    }
    return remoteFailure
}

internal fun classifyRemoteComicImageFailure(throwable: Throwable?): ComicImageFailure {
    if (throwable == null) return ComicImageFailure.IMAGE_UNREADABLE
    var current: Throwable? = throwable
    var depth = 0
    var hasTimeoutCause = false
    var hasNetworkCause = false
    while (current != null && depth < MAX_CAUSE_DEPTH) {
        val cause = current
        // 任意层级的取消异常都优先原样传播，避免被更早遇到的超时或网络分类提前返回。
        if (cause is CancellationException) throw cause
        if (isComicTimeout(cause)) hasTimeoutCause = true
        if (isComicNetwork(cause)) hasNetworkCause = true
        current = cause.cause
        depth++
    }
    return when {
        hasTimeoutCause -> ComicImageFailure.TIMEOUT
        hasNetworkCause -> ComicImageFailure.NETWORK
        else -> ComicImageFailure.IMAGE_UNREADABLE
    }
}

private fun isComicTimeout(throwable: Throwable): Boolean {
    if (throwable is SocketTimeoutException || throwable is TimeoutException) return true
    return throwable is InterruptedIOException &&
        throwable.message?.contains("timeout", ignoreCase = true) == true
}

private fun isComicNetwork(throwable: Throwable): Boolean {
    // 仅明确连接类异常归网络；普通 IOException 可能来自解码或文件读取，不在此断言为网络。
    return throwable is ConnectException ||
        throwable is UnknownHostException ||
        throwable is NoRouteToHostException ||
        throwable is SocketException ||
        throwable is SSLException ||
        throwable is EOFException
}
