package com.crow.module_book.model.entity.comic.reader

import com.crow.module_book.model.resp.comic_page.Content

/**
 * 双列阅读模式里的一「面」。
 *
 * 一面最多放两页：正常是两页并排，章节首页在「首页单独显示」打开时单独占一面，
 * 章节末页若是奇数页也只剩一页——这时另一侧留背景色，与纸书末页一致。
 *
 * [mChapterPagePos] 存这一面里**第一页**的 1 基页号：进度记录、页码滑块、缩略图跳转
 * 都用它当锚点，所以一面上有两页时，记录的仍是靠前那一页。
 */
data class DoublePageItem(
    val mChapterID: Int = 0,
    val mChapterPagePos: Int = 1,
    val mPages: List<Content> = emptyList(),
)
