@file:Suppress("UNCHECKED_CAST")

package com.crow.base.ui.activity

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.GLOBAL_EVENT
import com.crow.base.application.type.BaseValue
import com.crow.base.model.bean.BaseActivityContextBean
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.ui.view.BaseViewTypefaceHook
import org.koin.android.ext.android.get
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/java/com/barry/base/activity
 * @Time: 2022/11/14 19:20
 * @Author: CrowForKotlin
 * @Description: BaseViewBindingActivityImpl 实现
 * @formatter:on
 **************************/
abstract class BaseActivityImpl :
    AppCompatActivity(),
    IBaseActivity {
    init {
        FlowBus.withUnSafety<Any>(GLOBAL_EVENT).register(lifecycleScope) { event ->
            if (isDestroyed) return@register
            onGlobalEvent(event)
            when (event) {
                is BaseValue -> {
                    get<Any>(named("FactoryImplementation")) {
                        parametersOf(BaseValue(event.mName, BaseActivityContextBean(this, layoutInflater, lifecycleScope, event.mValue)))
                    }
                }
            }
        }
    }

    private var mIsPause: Boolean = false
    override var mHandler: Handler? = Handler(Looper.getMainLooper())

    override fun isNeedLazyData(): Boolean = false

    override fun doLazyDataDelayTime(): Long = 300L

    override fun doLazyData() {}

    open fun onGlobalEvent(event: Any) {}

    open fun initData(savedInstanceState: Bundle?) {}

    abstract fun initView(savedInstanceState: Bundle?)

    abstract fun initListener()

    protected abstract fun getView(): View

    // 获取加载动画 是否需要延时执行数据
    override fun onResume() {
        super.onResume()
        mIsPause = false
        if (isNeedLazyData()) mHandler?.postDelayed({ doLazyData() }, doLazyDataDelayTime())
    }

    // 置空 mHandler
    override fun onDestroy() {
        super.onDestroy()
        mHandler?.removeCallbacksAndMessages(null)
        mHandler = null
    }

    override fun onPause() {
        super.onPause()
        mIsPause = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 必须抢在 super.onCreate 之前：AppCompat 在它自己的 onCreate 里装 LayoutInflater 工厂，
        // 那时 factory 已经不为空，它就会跳过。装在之后 = 本次布局里所有 TextView 都漏掉。
        BaseViewTypefaceHook.install(this)
        super.onCreate(savedInstanceState)
        setContentView(getView())
        initData(savedInstanceState)
        initView(savedInstanceState)
        initListener()
    }
}
