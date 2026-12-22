package com.crow.base.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.Lifecycle
import androidx.viewbinding.ViewBinding
import com.crow.base.application.type.BaseValue
import com.crow.base.model.bean.BaseMdDialogBean
import com.crow.base.tools.extensions.IMaterialDialogCallback
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.base.ui.viewmodel.mvi.BaseMviSuspendResult
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.base.ui.viewmodel.mvi.IBaseMvi
import org.koin.android.ext.android.get
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named

abstract class BaseMviFragment<out VB : ViewBinding> :
    BaseFragmentImpl(),
    IBaseMvi {
    companion object {
        const val MVI_FRAGMENT_VIEW_DESTROY = "BaseMviFragmentDestroyView"
    }

    private var bindingRef: VB? = null
    protected val mBinding get() = bindingRef!!

    private var contextRef: Context? = null
    protected val mContext: Context get() = contextRef!!

    protected var mBackDispatcher: OnBackPressedCallback? = null
    private var mDialogStorage: MutableMap<String, BaseMdDialogBean<ViewBinding>>? = null

    abstract fun getViewBinding(inflater: LayoutInflater): VB

    override fun initObserver(saveInstanceState: Bundle?) {}

    override fun initListener() {}

    override fun initView(savedInstanceState: Bundle?) {}

    override fun <I : BaseMviIntent> BaseMviViewModel<I>.onOutput(
        state: Lifecycle.State,
        baseMviSuspendResult: BaseMviSuspendResult<I>,
    ) {
        repeatOnLifecycle(state) { output { intent -> baseMviSuspendResult.onResult(intent) } }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        contextRef = requireContext()
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun getView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        val view = getViewBinding(inflater)
        bindingRef = view
        return view.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        bindingRef = null
        contextRef = null
        mBackDispatcher?.remove()
        mBackDispatcher = null
        unloadAllDialog()
        get<Any>(named("FactoryImplementation")) { parametersOf(BaseValue(MVI_FRAGMENT_VIEW_DESTROY, Unit)) }
    }

    protected fun immersionRoot() {
        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom, left = insets.left, right = insets.right)
        }
    }

    protected inline fun fragmentScope(
        noinline orElse: (() -> Unit)? = null,
        scope: () -> Unit,
    ) {
        if (isAdded && !isDetached) {
            scope()
        } else {
            orElse?.invoke()
        }
    }

    protected inline fun fragmentResumeScope(
        noinline orElse: (() -> Unit)? = null,
        scope: () -> Unit,
    ) {
        fragmentScope {
            if (isResumed) {
                scope()
            }
        }
    }

    protected fun loadDialog(
        key: String,
        binding: ViewBinding,
        callback: IMaterialDialogCallback,
    ): BaseMdDialogBean<ViewBinding> {
        val dialog = mContext.newMaterialDialog(callback)
        val bean = BaseMdDialogBean(binding, dialog)
        if (mDialogStorage == null) {
            mDialogStorage = mutableMapOf(key to bean)
        } else {
            mDialogStorage?.put(key, bean)
        }
        return bean
    }

    protected fun getDialog(key: String): BaseMdDialogBean<ViewBinding>? = mDialogStorage?.get(key)

    protected fun unloadDialog(key: String) {
        getDialog(key)?.apply { mAlertDialog.dismiss() }
        mDialogStorage?.remove(key)
    }

    private fun unloadAllDialog() {
        mDialogStorage?.entries?.forEach { entry -> entry.value.mAlertDialog.dismiss() }
        mDialogStorage?.clear()
    }
}
