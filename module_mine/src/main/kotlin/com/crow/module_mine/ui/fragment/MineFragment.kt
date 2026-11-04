package com.crow.module_mine.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.addCallback
import com.crow.base.tools.extensions.getNavigationBarHeight
import com.crow.base.tools.extensions.getStatusBarHeight
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_mine.databinding.MineFragmentBinding


class MineFragment : BaseMviFragment<MineFragmentBinding>(){


    /** 获取ViewBinding */
    override fun getViewBinding(inflater: LayoutInflater) = MineFragmentBinding.inflate(inflater)

    /** 初始化观察者 */
    override fun initObserver(saveInstanceState: Bundle?) {

    }

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        mBinding.root.setPadding(0, mContext.getStatusBarHeight(), 0, mContext.getNavigationBarHeight())

    }

    /** 初始化监听器 */
    override fun initListener() {

        mBinding.topbar.navigateIconClickGap { navigateBack() }

    }
}