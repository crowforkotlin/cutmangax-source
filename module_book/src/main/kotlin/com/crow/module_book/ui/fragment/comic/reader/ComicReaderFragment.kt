package com.crow.module_book.ui.fragment.comic.reader

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.log
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.helper.ComicGestureTip
import com.crow.module_book.ui.viewmodel.ComicViewModel
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.viewmodel.ext.android.activityViewModel

/**
 * BaseComicFragment
 *
 * 2024/3/4 01:53
 * @author crowforkotlin
 * @formatter:on
 */
abstract class  ComicReaderFragment<VB: ViewBinding> : BaseMviFragment<VB>() {

    /**
     * 漫画VM
     *
     * 2023-09-01 22:22:54 周五 下午
     */
    protected val mComicVm by activityViewModel<ComicViewModel>()

    var mWindowHeight: Int? = null
        private set


    fun sendActivityResult(event: Int, value: Any? = null) {
        if (value == null) {
            parentFragmentManager.setFragmentResult(ComicActivity.ACTIVITY_OPTION, bundleOf(ComicActivity.EVENT to event))
        } else {
            parentFragmentManager.setFragmentResult(ComicActivity.ACTIVITY_OPTION, bundleOf(ComicActivity.EVENT to event, ComicActivity.VALUE to value))
        }
    }

    open fun onClickAreaBottom() { }
    open fun onClickAreaTop() { }
    open fun onClickAreaLeft() { }
    open fun onClickAreaRight() { }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.doOnLayout { mWindowHeight = it.height }
        super.onViewCreated(view, savedInstanceState)
    }
    override fun initObserver(saveInstanceState: Bundle?) {
        viewLifecycleScope {
            ComicGestureTip.mCurrentGravityFlow.collectLatest { area ->
                when(area) {
                    ComicGestureTip.TOP -> onClickAreaTop()
                    ComicGestureTip.BOTTOM -> onClickAreaBottom()
                    ComicGestureTip.LEFT -> onClickAreaLeft()
                    ComicGestureTip.RIGHT -> onClickAreaRight()
                }
            }
        }
    }
}