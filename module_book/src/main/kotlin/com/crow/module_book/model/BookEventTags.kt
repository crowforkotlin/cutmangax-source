package com.crow.module_book.model

/**
 * 跨页面的 BaseEvent 标记。
 *
 * 阅读器翻页后置位 [LOGIN_CHAPTER_HAS_BEEN_SETED]，详情页据此决定列表高亮是否被本地进度覆盖；
 * 详情页离开时移除。被多个阅读器 Fragment 与详情页（Fragment/Compose 两套壳）共用，
 * 挂在任一 UI 类上都会让另一侧反向依赖该 UI 类，故放在 model 层供所有页面引用。
 */
object BookEventTags {
    const val LOGIN_CHAPTER_HAS_BEEN_SETED = "LOGIN_CHAPTER_HAS_BEEN_SETED"
    const val HIDDEN_CHANED = "HIDDEN_CHANGED"
}
