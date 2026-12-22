package com.crow.base.ui.view

import android.view.View
import android.view.ViewStub
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.log

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.base.ui.view
 * @Time: 2023/10/29 21:02
 * @Author: CrowForKotlin
 * @Description: BaseViewStub
 * @formatter:on
 **************************/
abstract class BaseViewStub<VB : ViewBinding>(
    private val mViewStub: ViewStub,
    val mLifecycle: Lifecycle,
    val mOnBinding: IBaseViewStub<VB>,
) : LifecycleEventObserver {
    /**
     * 错误视图
     *
     * 2023-10-29 20:59:42 周日 下午
     * @author crowforkotlin
     */
    var mView: View? = null

    var mVsBinding: VB? = null

    /**
     * 宿主是否已经销毁。
     *
     * ViewStub.inflate() 要求自身仍挂在父容器上，否则抛
     * `IllegalStateException: ViewStub must have a non-null ViewGroup viewParent`。
     * 淡出动画的 withEndAction 与外部 post 都可能在 Activity 销毁后才执行，
     * 所以销毁后直接放弃加载，而不是让 inflate 抛异常。
     */
    private var mDestroyed = false

    abstract fun bindViewBinding(view: View): VB

    /**
     * 当声明周期处于销毁状态时移除ErrorView 防止内存泄漏
     *
     * 2023-10-29 21:16:55 周日 下午
     * @author crowforkotlin
     */
    override fun onStateChanged(
        source: LifecycleOwner,
        event: Lifecycle.Event,
    ) {
        when (event) {
            Lifecycle.Event.ON_DESTROY -> {
                mDestroyed = true
                mView = null
                mVsBinding = null
                mLifecycle.removeObserver(this)
            }

            else -> {}
        }
    }

    /**
     * 加载错误视图
     *
     * 2023-10-29 21:07:58 周日 下午
     * @author crowforkotlin
     */
    fun loadLayout(
        visible: Boolean,
        animation: Boolean = false,
    ) {
        // 宿主已销毁或 ViewStub 已脱离父容器（宿主视图树被移除）时 inflate() 会抛
        // IllegalStateException，直接放弃本次加载。
        if (mDestroyed || (mView == null && mViewStub.parent == null)) return
        if (mView == null) {
            val view = runCatching { mViewStub.inflate() }.getOrNull() ?: return
            mView = view
            val binding = bindViewBinding(view)
            mVsBinding = binding
            mOnBinding.onBinding(view, binding)
            if (animation) {
                if (isVisible()) {
                    mView?.animateFadeIn()
                } else {
                    mView?.let { view ->
                        view.animateFadeOut().withEndAction {
                            view.isGone = true
                            mViewStub.isGone = true
                        }
                    }
                }
            } else {
                mView?.isGone = true
                mViewStub.isGone = true
            }
        } else {
            mView?.let { view ->
                when {
                    visible -> {
                        if (animation) {
                            mViewStub.isVisible = true
                            view.animateFadeIn()
                        } else {
                            mViewStub.isVisible = true
                        }
                    }

                    animation -> {
                        view.animateFadeOut().withEndAction {
                            view.isGone = true
                            mViewStub.isGone = true
                        }
                    }

                    else -> {
                        view.isGone = true
                        mViewStub.isGone = true
                    }
                }
            }
        }
    }

    /**
     * ErrorView 和 ViewStub 是否可见
     *
     * 2023-10-29 21:16:42 周日 下午
     * @author crowforkotlin
     */
    fun isVisible(): Boolean = mView?.isVisible == true || mViewStub.isVisible

    /**
     * ErrorView 和 ViewStub 是否消失
     *
     * 2023-10-29 21:29:27 周日 下午
     * @author crowforkotlin
     */
    fun isGone(): Boolean = mView?.isGone == true || mViewStub.isGone
}
