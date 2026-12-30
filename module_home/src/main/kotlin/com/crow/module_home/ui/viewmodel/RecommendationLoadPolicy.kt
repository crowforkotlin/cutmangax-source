package com.crow.module_home.ui.viewmodel

/** 失败后仅允许显式重试恢复预取。 */
internal fun canLoadRecommendation(
    loading: Boolean,
    exhausted: Boolean,
    failed: Boolean,
): Boolean = !loading && !exhausted && !failed

/** 只有失败且没有请求进行时才接受手动重试。 */
internal fun canRetryRecommendation(
    loading: Boolean,
    failed: Boolean,
): Boolean = failed && !loading
