package com.crow.mangax.ui.compose

/** 仅无内容且正在加载的页面显示骨架，失败态和刷新中的旧内容保持可见。 */
fun shouldShowLoadingSkeleton(
    hasContent: Boolean,
    loading: Boolean,
    failed: Boolean,
): Boolean = !hasContent && loading && !failed
