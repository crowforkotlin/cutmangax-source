package com.crow.module_book.ui.fragment

import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.scwang.smart.refresh.layout.SmartRefreshLayout

/**
 * 漫画 / 小说详情页里基类要操作的那部分视图。
 *
 * 两个页面曾经共用一份 `book_fragment.xml`，基类直接持有 `BookFragmentBinding`，
 * 于是任何一侧想改布局都必须连累另一侧。拆成两份布局后，基类拿不到具体 binding 类型，
 * 只能按"两页都保证存在的视图"访问——这个接口就是那份保证。
 *
 * 只放基类真正用到的视图；子类自己的视图（下载按钮、阅读按钮等）不进这里，
 * 它们直接用自己的 `mBinding` 访问，两页各写各的。
 *
 * 顶栏、封面 / 元信息 / 操作按钮 / 简介、失败提示给的是 [ComposeView] 而不是具体控件：
 * 这些内容由 Compose 函数渲染，基类只负责把内容挂上去。
 * 剩下的下拉刷新、两个 TabLayout、章节 RecyclerView 仍是 XML 控件（下一步再迁）。
 */
interface BookInfoViews {

    /** 顶栏（返回 + 书名），内容见 [com.crow.module_book.ui.compose.BookInfoTopBar] */
    val bookInfoTopBar: ComposeView

    /** 封面卡片与加载进度，内容见 [com.crow.module_book.ui.compose.BookCoverCard] */
    val bookInfoCover: ComposeView

    /** 元信息块（状态 / 作者 / 热度 / 更新 / 最新章节），内容见 [com.crow.module_book.ui.compose.BookMetaBlock] */
    val bookInfoMeta: ComposeView

    /** 收藏 / 下载 / 评论 / 阅读四个操作按钮，内容见 [com.crow.module_book.ui.compose.BookActionRow] */
    val bookInfoActions: ComposeView

    /** 主题标签与简介，内容见 [com.crow.module_book.ui.compose.BookDescBlock] */
    val bookInfoDesc: ComposeView

    /** 章节列表加载失败的提示，内容见 [com.crow.module_book.ui.compose.BookInfoErrorTips] */
    val comicInfoErrorTips: ComposeView

    /** 下拉刷新容器，基类用它驱动整页刷新 */
    val bookInfoRefresh: SmartRefreshLayout

    /** 分组选择器（Compose 渲染；漫画有分组，小说永远不添加分组） */
    val moreTabLayout: ComposeView

    /** 章节分段选择器（0-100 话 / 101-200 话），Compose 渲染 */
    val chapterTabLayout: ComposeView

    val chapterList: View

    /** 章节列表当前条数：列表已改成 Compose 的子类直接返回状态大小 */
    val chapterCount: Int

    /**
     * 章节列表容器。
     *
     * 基类在章节为空时淡出它。id 必须与布局里的 `base_child` 一致，
     * 因为 `MangaXNestedContentScrollBehavior` 是拿 `R.id.base_child` 硬查的。
     */
    val baseChild: View
}
