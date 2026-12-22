package com.crow.base.ui.activity

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.base.ui.viewmodel.mvi.BaseMviSuspendResult
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.base.ui.viewmodel.mvi.IBaseMvi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/kotlin/com/crow/base/ui/activity
 * @Time: 2023/4/6 14:31
 * @Author: CrowForKotlin
 * @Description: BaseMviActivity
 * @formatter:on
 **************************/
abstract class BaseMviActivity<out VB : ViewBinding> :
    BaseActivityImpl(),
    IBaseMvi {
    protected val mBinding by lazy { getViewBinding() }

    override fun initView(savedInstanceState: Bundle?) {}

    override fun initListener() {}

    // 子类强制重写下方三个函数 获取ViewModel ViewBinding OnCreate初始化
    abstract fun getViewBinding(): VB

    open fun initObserver(savedInstanceState: Bundle?) {}

    override fun <I : BaseMviIntent> BaseMviViewModel<I>.onOutput(
        state: Lifecycle.State,
        baseMviSuspendResult: BaseMviSuspendResult<I>,
    ) {
        repeatOnLifecycle(state) { output { intent -> baseMviSuspendResult.onResult(intent) } }
    }

    override fun getView(): View = mBinding.root

    override fun onCreate(savedInstanceState: Bundle?) {
        initObserver(savedInstanceState)
        super.onCreate(savedInstanceState)
//        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    }

    inline fun lifecycleScope(crossinline scope: suspend CoroutineScope.() -> Unit) {
        lifecycleScope.launch { scope() }
    }
}
