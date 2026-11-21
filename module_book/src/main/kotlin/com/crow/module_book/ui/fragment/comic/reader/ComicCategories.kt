package com.crow.module_book.ui.fragment.comic.reader

import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import com.crow.base.tools.extensions.navigate
import com.crow.module_book.R
import com.crow.module_book.ui.activity.ComicActivity
import org.koin.android.ext.android.get
import org.koin.core.qualifier.named

/**
 * 漫画类别
 *
 * 2023-11-05 02:25:40 周日 上午
 * @author crowforkotlin
 */
class ComicCategories(
    private val mActivity: ComicActivity,
    private val mHost: FragmentContainerView
) {

    /**
     * StaticArea
     *
     * 2023-11-05 02:25:16 周日 上午
     * @author crowforkotlin
     */
    companion object {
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
    /**
     * 应用
     *
     * 2023-11-05 02:26:01 周日 上午
     * @author crowforkotlin
     */
    fun apply(type: Int) {
        CURRENT_READER_MODE = type
        val hostId = mHost.id
        mActivity.supportFragmentManager.apply {
            when (type) {
                READER_MODE_STRIPT -> {
                    navigate(hostId, ComicStriptFragment())
                }
                READER_MODE_STANDARD -> {
                    navigate(hostId, ComicStandardFragment())
                }
                READER_MODE_PAGE_HORIZONTAL_LTR -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageHorizontalFragment().also { it.arguments = bundleOf("CATEGORIES" to R.string.book_comic_page_horizontal_ltr, "REVERSE" to false) }
                    )
                }
                READER_MODE_PAGE_VERTICAL_TTB -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageVerticalFragment().also { it.arguments = bundleOf("REVERSE" to false) }
                    )
                }
                READER_MODE_PAGE_HORIZONTAL_RTL -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageHorizontalFragment().also { it.arguments = bundleOf("REVERSE" to true) }
                    )
                }
                READER_MODE_PAGE_VERTICAL_BTT -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageVerticalFragment() .also { it.arguments = bundleOf("REVERSE" to true) }
                    )
                }
                READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageDoubleFragment().also { it.arguments = bundleOf("REVERSE" to false) }
                    )
                }
                READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL -> {
                    navigate(
                        id = hostId,
                        fragment = ComicPageDoubleFragment().also { it.arguments = bundleOf("REVERSE" to true) }
                    )
                }
            }
        }
    }
}
