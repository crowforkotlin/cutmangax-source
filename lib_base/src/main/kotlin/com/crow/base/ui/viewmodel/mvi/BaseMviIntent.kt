package com.crow.base.ui.viewmodel.mvi

import com.crow.base.ui.viewmodel.BaseViewState

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/kotlin/com/crow/base/viewmodel/mvi
 * @Time: 2023/3/9 19:18
 * @Author: CrowForKotlin
 * @Description: BaseMviEvent
 * @formatter:on
 **************************/
open class BaseMviIntent(
    var mViewState: BaseViewState = BaseViewState.Default,
    private var mState: Boolean = true,
) : Cloneable {
    // 请求对象会被继续写入终态，排队中的加载事件必须保留发出时的状态。
    internal fun snapshot(): BaseMviIntent = super.clone() as BaseMviIntent

    fun withState(state: () -> Unit) {
        if (mState) {
            state()
        }
        mState = false
    }
}
