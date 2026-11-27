package com.crow.module_book.ui.fragment.comic.reader

/**
 * 漫画阅读模式、点击区域与翻页距离常量定义。
 *
 * 画布已迁至 Compose（`reader/canvas/`），不再由本类切 Fragment；
 * 保留同一包名与全部常量，供设置页与偏好存储共用。
 */
object ComicCategories {
    var CURRENT_READER_MODE = 0
    var CURRENT_AREA = 1

    const val READER_MODE_STRIPT = 0
    const val READER_MODE_STANDARD = 1
    const val READER_MODE_PAGE_HORIZONTAL_LTR = 2
    const val READER_MODE_PAGE_HORIZONTAL_RTL = 3
    const val READER_MODE_PAGE_VERTICAL_TTB = 4
    const val READER_MODE_PAGE_VERTICAL_BTT = 5
    /** 双列（一面两页）：从左至右 */
    const val READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR = 6
    /** 双列（一面两页）：从右至左 */
    const val READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL = 7

    const val CLOSE = 0
    const val ENABLE = 1

    const val AREA_ADAPTIVE = 1
    const val AREA_LEFT_RIGHT = 2
    const val AREA_L_SHAPE = 3
    const val AREA_TOP_BOTTOM = 4

    const val SCROLL_CUSTOM = 1
    const val SCROLL_HALF = 2
    const val PAGE = 3
    const val NEXT_PAGE = 4
    const val PREV_PAGE = 5
    const val NEXT_CHAPTER = 6
    const val PREV_CHAPTER = 7

    const val LOCK_OR_UNLOCK_SCREEN = 1
    const val COMMENT_ON_OFF = 2
}
