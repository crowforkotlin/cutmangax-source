package com.crow.module_home.ui.viewmodel

/** 仅在首屏失败后，用请求开始以来的新连接重试一次。 */
internal fun shouldRetryHomeOnConnection(
    active: Boolean,
    hasContent: Boolean,
    refreshing: Boolean,
    initialFailed: Boolean,
    connection: Long?,
    lastAttemptConnection: Long?,
): Boolean =
    active && !hasContent && !refreshing && initialFailed && connection != null &&
        (lastAttemptConnection == null || connection > lastAttemptConnection)
